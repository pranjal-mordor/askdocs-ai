package com.askdocs.ai.retrieval;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.repository.DocumentChunkRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Proves the full composed retrieval flow end to end: question text -> EmbeddingClient (a
 * deterministic test fake, never real OpenAI) -> RetrievalServiceImpl -> real pgvector query ->
 * real PostgreSQL. Everything except the OpenAI SDK boundary is the real production wiring,
 * mirroring the pattern already established by DocumentIngestionPersistenceIntegrationTest.
 * Skips cleanly (does not fail) if PostgreSQL + pgvector is not reachable.
 */
@SpringBootTest
class RetrievalServiceIntegrationTest {

    private static final String DB_URL = System.getenv().getOrDefault("ASKDOCS_DB_URL", "jdbc:postgresql://localhost:5432/askdocs");
    private static final String DB_USERNAME = System.getenv().getOrDefault("ASKDOCS_DB_USERNAME", "askdocs");
    private static final String DB_PASSWORD = System.getenv("ASKDOCS_DB_PASSWORD");

    private static final String QUESTION = "What is the refund policy?";

    @Autowired
    private RetrievalService retrievalService;

    @Autowired
    private DocumentChunkRepository documentChunkRepository;

    private UUID documentId;

    @BeforeAll
    static void requireReachablePostgres() {
        boolean reachable;
        try (Connection connection = DriverManager.getConnection(DB_URL, DB_USERNAME, DB_PASSWORD)) {
            reachable = connection.isValid(2);
        } catch (Exception e) {
            reachable = false;
        }
        assumeTrue(reachable, "Skipping: PostgreSQL + pgvector not reachable at " + DB_URL
                + ". Run `docker compose up -d` with ASKDOCS_DB_PASSWORD set to exercise this test.");
    }

    @AfterEach
    void cleanUp() {
        if (documentId != null) {
            documentChunkRepository.findByDocumentIdOrderByChunkIndex(documentId)
                    .forEach(documentChunkRepository::delete);
        }
    }

    @Test
    void retrieve_byQuestionText_findsClosestPersistedChunkThroughRealPipeline() {
        documentId = UUID.randomUUID();
        DocumentChunk closest = persistChunk(documentId, 0, "closest chunk", questionEmbedding());
        persistChunk(documentId, 1, "far chunk", orthogonalTo(questionEmbedding()));

        List<RetrievedChunk> results = retrievalService.retrieve(documentId, QUESTION, 1);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).chunkId()).isEqualTo(closest.getId());
        assertThat(results.get(0).text()).isEqualTo("closest chunk");
    }

    private DocumentChunk persistChunk(UUID documentId, int chunkIndex, String text, float[] embedding) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(documentId);
        chunk.setChunkIndex(chunkIndex);
        chunk.setText(text);
        chunk.setTokenCount(1);
        chunk.setEmbedding(embedding);
        chunk.setCreatedAt(Instant.now());
        return documentChunkRepository.saveAndFlush(chunk);
    }

    private static float[] questionEmbedding() {
        float[] vector = new float[1536];
        vector[0] = 1f;
        return vector;
    }

    private static float[] orthogonalTo(float[] vector) {
        float[] result = new float[1536];
        result[1] = 1f;
        return result;
    }

    @TestConfiguration
    static class DeterministicEmbeddingClientConfig {

        @Bean
        @Primary
        EmbeddingClient deterministicEmbeddingClient() {
            Map<String, float[]> knownQuestions = Map.of(QUESTION, questionEmbedding());
            return texts -> texts.stream().map(text -> {
                float[] embedding = knownQuestions.get(text);
                if (embedding == null) {
                    throw new IllegalStateException("No deterministic embedding configured for: " + text);
                }
                return embedding;
            }).toList();
        }
    }
}
