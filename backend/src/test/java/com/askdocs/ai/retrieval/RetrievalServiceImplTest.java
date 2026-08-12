package com.askdocs.ai.retrieval;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.exception.InvalidRetrievalRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RetrievalServiceImplTest {

    @Mock
    private EmbeddingClient embeddingClient;

    @Mock
    private DocumentChunkRepository documentChunkRepository;

    private RetrievalService retrievalService;

    @BeforeEach
    void setUp() {
        retrievalService = new RetrievalServiceImpl(embeddingClient, documentChunkRepository);
    }

    @Test
    void retrieveByVector_success_mapsRepositoryResultsToRetrievedChunks() {
        UUID documentId = UUID.randomUUID();
        float[] queryEmbedding = validEmbedding();
        DocumentChunk chunk = newChunk(documentId, 2, 5, "chunk text");
        when(documentChunkRepository.findNearestByDocumentId(documentId, queryEmbedding, 3)).thenReturn(List.of(chunk));

        List<RetrievedChunk> results = retrievalService.retrieve(documentId, queryEmbedding, 3);

        assertThat(results).hasSize(1);
        RetrievedChunk result = results.get(0);
        assertThat(result.chunkId()).isEqualTo(chunk.getId());
        assertThat(result.documentId()).isEqualTo(documentId);
        assertThat(result.pageNumber()).isEqualTo(2);
        assertThat(result.chunkIndex()).isEqualTo(5);
        assertThat(result.text()).isEqualTo("chunk text");
    }

    @Test
    void retrieveByVector_nonPositiveTopK_throwsWithoutQueryingRepository() {
        UUID documentId = UUID.randomUUID();

        assertThatThrownBy(() -> retrievalService.retrieve(documentId, validEmbedding(), 0))
                .isInstanceOf(InvalidRetrievalRequestException.class);

        verifyNoInteractions(documentChunkRepository);
    }

    @Test
    void retrieveByVector_wrongDimensionality_throwsExplicitlyWithoutQueryingRepository() {
        UUID documentId = UUID.randomUUID();

        assertThatThrownBy(() -> retrievalService.retrieve(documentId, new float[10], 3))
                .isInstanceOf(InvalidRetrievalRequestException.class)
                .hasMessageContaining("dimensions");

        verifyNoInteractions(documentChunkRepository);
    }

    @Test
    void retrieveByQuestion_usesEmbeddingClientThenDelegatesToVectorRetrieval() {
        UUID documentId = UUID.randomUUID();
        float[] queryEmbedding = validEmbedding();
        DocumentChunk chunk = newChunk(documentId, null, 0, "answer text");
        when(embeddingClient.embed(List.of("What is the refund policy?"))).thenReturn(List.of(queryEmbedding));
        when(documentChunkRepository.findNearestByDocumentId(documentId, queryEmbedding, 5)).thenReturn(List.of(chunk));

        List<RetrievedChunk> results = retrievalService.retrieve(documentId, "What is the refund policy?", 5);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).text()).isEqualTo("answer text");
        verify(embeddingClient).embed(List.of("What is the refund policy?"));
    }

    @Test
    void retrieveByQuestion_blankQuestion_throwsWithoutCallingEmbeddingClient() {
        UUID documentId = UUID.randomUUID();

        assertThatThrownBy(() -> retrievalService.retrieve(documentId, "   ", 5))
                .isInstanceOf(InvalidRetrievalRequestException.class);

        verifyNoInteractions(embeddingClient);
    }

    @Test
    void retrieveByQuestion_embeddingClientReturnsWrongCount_throwsWithoutQueryingRepository() {
        UUID documentId = UUID.randomUUID();
        when(embeddingClient.embed(any())).thenReturn(List.of());

        assertThatThrownBy(() -> retrievalService.retrieve(documentId, "a question", 5))
                .isInstanceOf(InvalidRetrievalRequestException.class);

        verifyNoInteractions(documentChunkRepository);
    }

    @Test
    void retrieveByQuestion_embeddingClientReturnsWrongDimensionality_throwsExplicitly() {
        UUID documentId = UUID.randomUUID();
        when(embeddingClient.embed(any())).thenReturn(List.of(new float[10]));

        assertThatThrownBy(() -> retrievalService.retrieve(documentId, "a question", 5))
                .isInstanceOf(InvalidRetrievalRequestException.class)
                .hasMessageContaining("dimensions");

        verifyNoInteractions(documentChunkRepository);
    }

    private static DocumentChunk newChunk(UUID documentId, Integer pageNumber, int chunkIndex, String text) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setId(UUID.randomUUID());
        chunk.setDocumentId(documentId);
        chunk.setPageNumber(pageNumber);
        chunk.setChunkIndex(chunkIndex);
        chunk.setText(text);
        chunk.setTokenCount(1);
        chunk.setEmbedding(validEmbedding());
        chunk.setCreatedAt(Instant.now());
        return chunk;
    }

    private static float[] validEmbedding() {
        return new float[1536];
    }
}
