package com.askdocs.document.service;

import com.askdocs.document.chunking.ChunkingService;
import com.askdocs.document.dto.DocumentResponse;
import com.askdocs.document.dto.UploadDocumentResponse;
import com.askdocs.document.entity.Document;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.entity.DocumentStatus;
import com.askdocs.document.extraction.DocumentTypeDetector;
import com.askdocs.document.extraction.ExtractedDocument;
import com.askdocs.document.extraction.SupportedDocumentType;
import com.askdocs.document.extraction.TextExtractor;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.document.repository.DocumentRepository;
import com.askdocs.document.storage.DocumentStorage;
import com.askdocs.exception.DocumentNotFoundException;
import com.askdocs.exception.DocumentNotReadyException;
import com.askdocs.exception.DocumentProcessingException;
import com.askdocs.exception.InvalidDocumentUploadException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DocumentServiceImpl implements DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository documentChunkRepository;
    private final DocumentTypeDetector documentTypeDetector;
    private final DocumentStorage documentStorage;
    private final TextExtractor textExtractor;
    private final ChunkingService chunkingService;
    private final ChunkEmbeddingService chunkEmbeddingService;

    public DocumentServiceImpl(DocumentRepository documentRepository,
                                DocumentChunkRepository documentChunkRepository,
                                DocumentTypeDetector documentTypeDetector,
                                DocumentStorage documentStorage,
                                TextExtractor textExtractor,
                                ChunkingService chunkingService,
                                ChunkEmbeddingService chunkEmbeddingService) {
        this.documentRepository = documentRepository;
        this.documentChunkRepository = documentChunkRepository;
        this.documentTypeDetector = documentTypeDetector;
        this.documentStorage = documentStorage;
        this.textExtractor = textExtractor;
        this.chunkingService = chunkingService;
        this.chunkEmbeddingService = chunkEmbeddingService;
    }

    @Override
    public UploadDocumentResponse uploadDocument(UploadDocumentCommand command) {
        validate(command);

        SupportedDocumentType type = documentTypeDetector.detect(command.originalFilename(), command.content());

        Document document = createDocumentRecord(command);

        try {
            String storageKey = documentStorage.store(document.getId(), new ByteArrayInputStream(command.content()));
            document.setStorageKey(storageKey);

            ExtractedDocument extracted = textExtractor.extract(type, command.content());
            document.setPageCount(extracted.pageCount());

            List<DocumentChunk> chunks = chunkingService.chunk(document.getId(), extracted);
            if (chunks.isEmpty()) {
                throw new DocumentProcessingException(
                        "Chunking produced no chunks; the document may be empty or contain only whitespace.", null);
            }
            chunkEmbeddingService.embedAndPersist(chunks);

            document.setStatus(DocumentStatus.READY);
            document.setUpdatedAt(Instant.now());
            Document ready = documentRepository.save(document);

            return new UploadDocumentResponse(ready.getId(), ready.getStatus());
        } catch (DocumentProcessingException e) {
            // Invariant: when storage, extraction, chunking, or embedding fails after the Document
            // row is created, the FAILED status must be persisted before the exception is propagated.
            document.setStatus(DocumentStatus.FAILED);
            document.setUpdatedAt(Instant.now());
            documentRepository.save(document);
            throw e;
        }
    }

    @Override
    public void requireReady(UUID documentId) {
        Document document = findDocumentOrThrow(documentId);
        if (document.getStatus() != DocumentStatus.READY) {
            throw new DocumentNotReadyException(
                    "Document is not ready for questions (status: " + document.getStatus() + ").");
        }
    }

    @Override
    public List<DocumentResponse> listDocuments() {
        return documentRepository.findAll().stream()
                .map(DocumentServiceImpl::toResponse)
                .toList();
    }

    @Override
    public DocumentResponse getDocument(UUID documentId) {
        return toResponse(findDocumentOrThrow(documentId));
    }

    @Override
    @Transactional
    public void deleteDocument(UUID documentId) {
        Document document = findDocumentOrThrow(documentId);

        // Database rows are deleted first; the irreversible, non-transactional filesystem delete
        // happens last, immediately before this method (and its transaction) returns/commits. If
        // anything above throws, the transaction rolls back and the file is never touched. If the
        // file delete itself fails, the transaction also rolls back, undoing the (still only
        // staged, not yet committed) row deletions - so the database is never left pointing at a
        // file that has already been removed. The one residual risk this cannot eliminate - a crash
        // between the file actually being removed and the transaction durably committing - is
        // accepted for V1 rather than adding two-phase-commit/saga machinery.
        documentChunkRepository.deleteByDocumentId(documentId);
        documentRepository.deleteById(documentId);
        if (document.getStorageKey() != null) {
            documentStorage.delete(document.getStorageKey());
        }
    }

    private Document findDocumentOrThrow(UUID documentId) {
        return documentRepository.findById(documentId)
                .orElseThrow(() -> new DocumentNotFoundException("Document not found: " + documentId));
    }

    private static DocumentResponse toResponse(Document document) {
        return new DocumentResponse(document.getId(), document.getOriginalFilename(), document.getContentType(),
                document.getFileSize(), document.getPageCount(), document.getStatus(), document.getUploadedAt(),
                document.getUpdatedAt());
    }

    private Document createDocumentRecord(UploadDocumentCommand command) {
        Instant now = Instant.now();
        Document document = new Document();
        document.setOriginalFilename(command.originalFilename());
        document.setContentType(command.contentType());
        document.setFileSize(command.fileSize());
        document.setStatus(DocumentStatus.PROCESSING);
        document.setUploadedAt(now);
        document.setUpdatedAt(now);
        return documentRepository.save(document);
    }

    private void validate(UploadDocumentCommand command) {
        if (command.originalFilename() == null || command.originalFilename().isBlank()) {
            throw new InvalidDocumentUploadException("Uploaded file must have a filename.");
        }
        if (command.fileSize() <= 0) {
            throw new InvalidDocumentUploadException("Uploaded file must not be empty.");
        }
    }
}
