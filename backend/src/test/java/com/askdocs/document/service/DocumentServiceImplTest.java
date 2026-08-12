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
import com.askdocs.exception.DocumentProcessingException;
import com.askdocs.exception.InvalidDocumentUploadException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceImplTest {

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private DocumentChunkRepository documentChunkRepository;

    @Mock
    private DocumentTypeDetector documentTypeDetector;

    @Mock
    private DocumentStorage documentStorage;

    @Mock
    private TextExtractor textExtractor;

    @Mock
    private ChunkingService chunkingService;

    @Mock
    private ChunkEmbeddingService chunkEmbeddingService;

    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        documentService = new DocumentServiceImpl(documentRepository, documentChunkRepository, documentTypeDetector,
                documentStorage, textExtractor, chunkingService, chunkEmbeddingService);
    }

    @Test
    void uploadDocument_success_setsReadyWithStorageKeyAndPageCount() {
        UploadDocumentCommand command = new UploadDocumentCommand("report.pdf", "application/pdf", 1024L, "content".getBytes());
        UUID generatedId = UUID.randomUUID();

        when(documentTypeDetector.detect(eq("report.pdf"), any())).thenReturn(SupportedDocumentType.PDF);
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            if (document.getId() == null) {
                document.setId(generatedId);
            }
            return document;
        });
        when(documentStorage.store(eq(generatedId), any(InputStream.class))).thenReturn(generatedId.toString());
        ExtractedDocument extracted = new ExtractedDocument("text", 3, null);
        when(textExtractor.extract(eq(SupportedDocumentType.PDF), any())).thenReturn(extracted);
        List<DocumentChunk> chunks = List.of(new DocumentChunk());
        when(chunkingService.chunk(eq(generatedId), eq(extracted))).thenReturn(chunks);

        UploadDocumentResponse response = documentService.uploadDocument(command);

        assertThat(response.documentId()).isEqualTo(generatedId);
        assertThat(response.status()).isEqualTo(DocumentStatus.READY);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, times(2)).save(captor.capture());
        Document finalState = captor.getValue();
        assertThat(finalState.getStorageKey()).isEqualTo(generatedId.toString());
        assertThat(finalState.getPageCount()).isEqualTo(3);
        assertThat(finalState.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(finalState.getUpdatedAt()).isNotNull();

        verify(chunkEmbeddingService).embedAndPersist(chunks);
    }

    @Test
    void uploadDocument_zeroChunks_setsFailedAndDoesNotEmbed() {
        UploadDocumentCommand command = new UploadDocumentCommand("empty.txt", "text/plain", 10L, "   ".getBytes());
        UUID generatedId = UUID.randomUUID();

        when(documentTypeDetector.detect(eq("empty.txt"), any())).thenReturn(SupportedDocumentType.TXT);
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            if (document.getId() == null) {
                document.setId(generatedId);
            }
            return document;
        });
        when(documentStorage.store(eq(generatedId), any(InputStream.class))).thenReturn(generatedId.toString());
        ExtractedDocument extracted = new ExtractedDocument("   ", null, null);
        when(textExtractor.extract(eq(SupportedDocumentType.TXT), any())).thenReturn(extracted);
        when(chunkingService.chunk(eq(generatedId), eq(extracted))).thenReturn(List.of());

        assertThatThrownBy(() -> documentService.uploadDocument(command))
                .isInstanceOf(DocumentProcessingException.class);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, times(2)).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(DocumentStatus.FAILED);

        verify(chunkEmbeddingService, never()).embedAndPersist(any());
    }

    @Test
    void uploadDocument_embeddingFailure_setsFailedAndRethrows() {
        UploadDocumentCommand command = new UploadDocumentCommand("report.pdf", "application/pdf", 1024L, "content".getBytes());
        UUID generatedId = UUID.randomUUID();

        when(documentTypeDetector.detect(eq("report.pdf"), any())).thenReturn(SupportedDocumentType.PDF);
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            if (document.getId() == null) {
                document.setId(generatedId);
            }
            return document;
        });
        when(documentStorage.store(eq(generatedId), any(InputStream.class))).thenReturn(generatedId.toString());
        ExtractedDocument extracted = new ExtractedDocument("text", 3, null);
        when(textExtractor.extract(eq(SupportedDocumentType.PDF), any())).thenReturn(extracted);
        List<DocumentChunk> chunks = List.of(new DocumentChunk());
        when(chunkingService.chunk(eq(generatedId), eq(extracted))).thenReturn(chunks);
        doThrow(new DocumentProcessingException("Failed to generate embeddings.", new RuntimeException("boom")))
                .when(chunkEmbeddingService).embedAndPersist(chunks);

        assertThatThrownBy(() -> documentService.uploadDocument(command))
                .isInstanceOf(DocumentProcessingException.class);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, times(2)).save(captor.capture());
        Document finalState = captor.getValue();
        assertThat(finalState.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(finalState.getUpdatedAt()).isNotNull();
    }

    @Test
    void uploadDocument_extractionFailure_setsFailedAndRethrows() {
        UploadDocumentCommand command = new UploadDocumentCommand("report.pdf", "application/pdf", 1024L, "content".getBytes());
        UUID generatedId = UUID.randomUUID();

        when(documentTypeDetector.detect(eq("report.pdf"), any())).thenReturn(SupportedDocumentType.PDF);
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            if (document.getId() == null) {
                document.setId(generatedId);
            }
            return document;
        });
        when(documentStorage.store(eq(generatedId), any(InputStream.class))).thenReturn(generatedId.toString());
        when(textExtractor.extract(eq(SupportedDocumentType.PDF), any()))
                .thenThrow(new DocumentProcessingException("Failed to extract text.", new RuntimeException("boom")));

        assertThatThrownBy(() -> documentService.uploadDocument(command))
                .isInstanceOf(DocumentProcessingException.class);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, times(2)).save(captor.capture());
        Document finalState = captor.getValue();
        assertThat(finalState.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(finalState.getUpdatedAt()).isNotNull();
    }

    @Test
    void uploadDocument_storageFailure_setsFailedAndRethrows() {
        UploadDocumentCommand command = new UploadDocumentCommand("report.pdf", "application/pdf", 1024L, "content".getBytes());
        UUID generatedId = UUID.randomUUID();

        when(documentTypeDetector.detect(eq("report.pdf"), any())).thenReturn(SupportedDocumentType.PDF);
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            if (document.getId() == null) {
                document.setId(generatedId);
            }
            return document;
        });
        when(documentStorage.store(eq(generatedId), any(InputStream.class)))
                .thenThrow(new DocumentProcessingException("Failed to store document bytes.", new RuntimeException("boom")));

        assertThatThrownBy(() -> documentService.uploadDocument(command))
                .isInstanceOf(DocumentProcessingException.class);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, times(2)).save(captor.capture());
        Document finalState = captor.getValue();
        assertThat(finalState.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(finalState.getUpdatedAt()).isNotNull();

        verify(textExtractor, never()).extract(any(), any());
    }

    @Test
    void uploadDocument_rejectsEmptyFile() {
        UploadDocumentCommand command = new UploadDocumentCommand("report.pdf", "application/pdf", 0L, new byte[0]);

        assertThatThrownBy(() -> documentService.uploadDocument(command))
                .isInstanceOf(InvalidDocumentUploadException.class);

        verify(documentRepository, never()).save(any());
    }

    @Test
    void uploadDocument_rejectsBlankFilename() {
        UploadDocumentCommand command = new UploadDocumentCommand("   ", "application/pdf", 1024L, "content".getBytes());

        assertThatThrownBy(() -> documentService.uploadDocument(command))
                .isInstanceOf(InvalidDocumentUploadException.class);

        verify(documentRepository, never()).save(any());
    }

    @Test
    void listDocuments_returnsAllDocumentsMappedToResponses() {
        Document document = readyDocument(UUID.randomUUID());
        when(documentRepository.findAll()).thenReturn(List.of(document));

        List<DocumentResponse> responses = documentService.listDocuments();

        assertThat(responses).hasSize(1);
        assertResponseMatches(responses.get(0), document);
    }

    @Test
    void listDocuments_noDocuments_returnsEmptyList() {
        when(documentRepository.findAll()).thenReturn(List.of());

        List<DocumentResponse> responses = documentService.listDocuments();

        assertThat(responses).isEmpty();
    }

    @Test
    void getDocument_existingDocument_returnsMappedResponse() {
        UUID documentId = UUID.randomUUID();
        Document document = readyDocument(documentId);
        when(documentRepository.findById(documentId)).thenReturn(Optional.of(document));

        DocumentResponse response = documentService.getDocument(documentId);

        assertResponseMatches(response, document);
    }

    @Test
    void getDocument_missingDocument_throwsDocumentNotFound() {
        UUID documentId = UUID.randomUUID();
        when(documentRepository.findById(documentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> documentService.getDocument(documentId))
                .isInstanceOf(DocumentNotFoundException.class);
    }

    @Test
    void deleteDocument_existingDocument_deletesChunksThenDocumentThenStoredFile() {
        UUID documentId = UUID.randomUUID();
        Document document = readyDocument(documentId);
        document.setStorageKey(documentId.toString());
        when(documentRepository.findById(documentId)).thenReturn(Optional.of(document));

        documentService.deleteDocument(documentId);

        verify(documentChunkRepository).deleteByDocumentId(documentId);
        verify(documentRepository).deleteById(documentId);
        verify(documentStorage).delete(documentId.toString());
    }

    @Test
    void deleteDocument_documentWithNoStorageKey_skipsStorageDeleteWithoutError() {
        UUID documentId = UUID.randomUUID();
        Document document = readyDocument(documentId);
        document.setStorageKey(null);
        when(documentRepository.findById(documentId)).thenReturn(Optional.of(document));

        documentService.deleteDocument(documentId);

        verify(documentChunkRepository).deleteByDocumentId(documentId);
        verify(documentRepository).deleteById(documentId);
        verify(documentStorage, never()).delete(any());
    }

    @Test
    void deleteDocument_missingDocument_throwsDocumentNotFoundAndDeletesNothing() {
        UUID documentId = UUID.randomUUID();
        when(documentRepository.findById(documentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> documentService.deleteDocument(documentId))
                .isInstanceOf(DocumentNotFoundException.class);

        verify(documentChunkRepository, never()).deleteByDocumentId(any());
        verify(documentRepository, never()).deleteById(any());
        verify(documentStorage, never()).delete(any());
    }

    private static Document readyDocument(UUID id) {
        Instant now = Instant.now();
        Document document = new Document();
        document.setId(id);
        document.setOriginalFilename("report.pdf");
        document.setContentType("application/pdf");
        document.setFileSize(2048L);
        document.setPageCount(4);
        document.setStatus(DocumentStatus.READY);
        document.setUploadedAt(now);
        document.setUpdatedAt(now);
        return document;
    }

    private static void assertResponseMatches(DocumentResponse response, Document document) {
        assertThat(response.id()).isEqualTo(document.getId());
        assertThat(response.originalFilename()).isEqualTo(document.getOriginalFilename());
        assertThat(response.contentType()).isEqualTo(document.getContentType());
        assertThat(response.fileSize()).isEqualTo(document.getFileSize());
        assertThat(response.pageCount()).isEqualTo(document.getPageCount());
        assertThat(response.status()).isEqualTo(document.getStatus());
        assertThat(response.uploadedAt()).isEqualTo(document.getUploadedAt());
        assertThat(response.updatedAt()).isEqualTo(document.getUpdatedAt());
    }
}
