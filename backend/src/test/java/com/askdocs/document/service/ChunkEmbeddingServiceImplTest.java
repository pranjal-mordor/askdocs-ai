package com.askdocs.document.service;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.exception.DocumentProcessingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChunkEmbeddingServiceImplTest {

    @Mock
    private EmbeddingClient embeddingClient;

    @Mock
    private DocumentChunkRepository documentChunkRepository;

    private ChunkEmbeddingService chunkEmbeddingService;

    @BeforeEach
    void setUp() {
        chunkEmbeddingService = new ChunkEmbeddingServiceImpl(embeddingClient, documentChunkRepository);
    }

    @Test
    void embedAndPersist_success_mapsEachEmbeddingToItsChunkAndSaves() {
        DocumentChunk first = newChunk("first text");
        DocumentChunk second = newChunk("second text");
        float[] firstEmbedding = vectorOf(1f);
        float[] secondEmbedding = vectorOf(2f);
        when(embeddingClient.embed(eq(List.of("first text", "second text"))))
                .thenReturn(List.of(firstEmbedding, secondEmbedding));

        chunkEmbeddingService.embedAndPersist(List.of(first, second));

        assertThat(first.getEmbedding()).isEqualTo(firstEmbedding);
        assertThat(second.getEmbedding()).isEqualTo(secondEmbedding);

        ArgumentCaptor<List<DocumentChunk>> captor = ArgumentCaptor.forClass(List.class);
        verify(documentChunkRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).containsExactly(first, second);
    }

    @Test
    void embedAndPersist_emptyChunkList_doesNotCallEmbeddingClientOrRepository() {
        chunkEmbeddingService.embedAndPersist(List.of());

        verifyNoInteractions(embeddingClient);
        verifyNoInteractions(documentChunkRepository);
    }

    @Test
    void embedAndPersist_unexpectedDimension_throwsAndDoesNotSave() {
        DocumentChunk chunk = newChunk("text");
        when(embeddingClient.embed(any())).thenReturn(List.of(new float[10]));

        assertThatThrownBy(() -> chunkEmbeddingService.embedAndPersist(List.of(chunk)))
                .isInstanceOf(DocumentProcessingException.class)
                .hasMessageContaining("dimensions");

        verify(documentChunkRepository, never()).saveAll(any());
    }

    @Test
    void embedAndPersist_mismatchedEmbeddingCount_throwsAndDoesNotSave() {
        DocumentChunk first = newChunk("first text");
        DocumentChunk second = newChunk("second text");
        when(embeddingClient.embed(any())).thenReturn(List.of(vectorOf(1f)));

        assertThatThrownBy(() -> chunkEmbeddingService.embedAndPersist(List.of(first, second)))
                .isInstanceOf(DocumentProcessingException.class);

        verify(documentChunkRepository, never()).saveAll(any());
    }

    @Test
    void embedAndPersist_repositoryPersistenceFailure_wrapsInDocumentProcessingExceptionPreservingCause() {
        DocumentChunk chunk = newChunk("text");
        when(embeddingClient.embed(any())).thenReturn(List.of(vectorOf(1f)));
        DataIntegrityViolationException persistenceFailure =
                new DataIntegrityViolationException("duplicate key value violates unique constraint");
        doThrow(persistenceFailure).when(documentChunkRepository).saveAll(any());

        assertThatThrownBy(() -> chunkEmbeddingService.embedAndPersist(List.of(chunk)))
                .isInstanceOf(DocumentProcessingException.class)
                .hasCause(persistenceFailure);
    }

    @Test
    void embedAndPersist_embeddingClientFails_propagatesAndDoesNotSave() {
        DocumentChunk chunk = newChunk("text");
        when(embeddingClient.embed(any()))
                .thenThrow(new DocumentProcessingException("OpenAI call failed.", new RuntimeException("boom")));

        assertThatThrownBy(() -> chunkEmbeddingService.embedAndPersist(List.of(chunk)))
                .isInstanceOf(DocumentProcessingException.class);

        verify(documentChunkRepository, never()).saveAll(any());
    }

    private static DocumentChunk newChunk(String text) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setText(text);
        return chunk;
    }

    private static float[] vectorOf(float marker) {
        float[] result = new float[1536];
        result[0] = marker;
        return result;
    }
}
