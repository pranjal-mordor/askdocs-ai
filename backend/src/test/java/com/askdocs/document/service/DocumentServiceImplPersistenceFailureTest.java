package com.askdocs.document.service;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.document.chunking.ChunkingService;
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
import com.askdocs.exception.DocumentProcessingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.InputStream;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Proves the full scenario end to end through the real DocumentServiceImpl + real
 * ChunkEmbeddingServiceImpl composition (not the ChunkEmbeddingService interface mock used by
 * DocumentServiceImplTest): storage, extraction, chunking, and embedding all succeed, then
 * DocumentChunkRepository.saveAll(...) fails with a realistic persistence exception. The Document
 * must end FAILED, not remain stuck in PROCESSING, and the exception reaching the caller must be a
 * DocumentProcessingException (not the raw persistence exception) with the original cause preserved.
 */
@ExtendWith(MockitoExtension.class)
class DocumentServiceImplPersistenceFailureTest {

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private DocumentTypeDetector documentTypeDetector;

    @Mock
    private DocumentStorage documentStorage;

    @Mock
    private TextExtractor textExtractor;

    @Mock
    private ChunkingService chunkingService;

    @Mock
    private EmbeddingClient embeddingClient;

    @Mock
    private DocumentChunkRepository documentChunkRepository;

    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        ChunkEmbeddingService chunkEmbeddingService = new ChunkEmbeddingServiceImpl(embeddingClient, documentChunkRepository);
        documentService = new DocumentServiceImpl(documentRepository, documentChunkRepository, documentTypeDetector,
                documentStorage, textExtractor, chunkingService, chunkEmbeddingService);
    }

    @Test
    void uploadDocument_chunkPersistenceFails_setsFailedInsteadOfStayingInProcessingAndWrapsCause() {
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
        DocumentChunk chunk = new DocumentChunk();
        chunk.setText("chunk text");
        when(chunkingService.chunk(eq(generatedId), eq(extracted))).thenReturn(List.of(chunk));
        when(embeddingClient.embed(List.of("chunk text"))).thenReturn(List.of(validEmbedding()));
        DataIntegrityViolationException persistenceFailure =
                new DataIntegrityViolationException("duplicate key value violates unique constraint");
        doThrow(persistenceFailure).when(documentChunkRepository).saveAll(any());

        assertThatThrownBy(() -> documentService.uploadDocument(command))
                .isInstanceOf(DocumentProcessingException.class)
                .hasCause(persistenceFailure);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, times(2)).save(captor.capture());
        Document finalState = captor.getValue();
        assertThat(finalState.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(finalState.getStatus()).isNotEqualTo(DocumentStatus.PROCESSING);
        assertThat(finalState.getUpdatedAt()).isNotNull();
    }

    private static float[] validEmbedding() {
        return new float[1536];
    }
}
