package com.askdocs.document.repository;

import com.askdocs.document.entity.DocumentChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Proves the real pgvector nearest-neighbor query in DocumentChunkRepository.findNearestByDocumentId
 * against a real PostgreSQL + pgvector instance (see docker-compose.yml): ascending cosine-distance
 * ordering, topK limiting, document isolation, and empty-result handling. No mocking, no H2, no
 * in-memory substitute; vector similarity is computed entirely by PostgreSQL, never in Java.
 * Skips cleanly (does not fail) if that database is not reachable, mirroring the existing
 * DocumentChunkRepositoryIntegrationTest infrastructure rather than inventing a second mechanism.
 */
@SpringBootTest
@Transactional
class DocumentChunkRepositoryRetrievalIntegrationTest {

    private static final String DB_URL = System.getenv().getOrDefault("ASKDOCS_DB_URL", "jdbc:postgresql://localhost:5432/askdocs");
    private static final String DB_USERNAME = System.getenv().getOrDefault("ASKDOCS_DB_USERNAME", "askdocs");
    private static final String DB_PASSWORD = System.getenv("ASKDOCS_DB_PASSWORD");

    @Autowired
    private DocumentChunkRepository documentChunkRepository;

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

    @Test
    void findNearestByDocumentId_ordersAllResultsByAscendingCosineDistance() {
        UUID documentId = UUID.randomUUID();
        DocumentChunk close = persistChunk(documentId, 0, "close", nearlyAligned());
        DocumentChunk medium = persistChunk(documentId, 1, "medium", fortyFiveDegrees());
        DocumentChunk far = persistChunk(documentId, 2, "far", orthogonal());
        DocumentChunk opposite = persistChunk(documentId, 3, "opposite", opposite());

        List<DocumentChunk> results = documentChunkRepository.findNearestByDocumentId(documentId, axisAligned(), 10);

        assertThat(results).extracting(DocumentChunk::getId)
                .containsExactly(close.getId(), medium.getId(), far.getId(), opposite.getId());
    }

    @Test
    void findNearestByDocumentId_topK_limitsResultsToRequestedCountKeepingClosestFirst() {
        UUID documentId = UUID.randomUUID();
        DocumentChunk close = persistChunk(documentId, 0, "close", nearlyAligned());
        DocumentChunk medium = persistChunk(documentId, 1, "medium", fortyFiveDegrees());
        persistChunk(documentId, 2, "far", orthogonal());
        persistChunk(documentId, 3, "opposite", opposite());

        List<DocumentChunk> results = documentChunkRepository.findNearestByDocumentId(documentId, axisAligned(), 2);

        assertThat(results).hasSize(2);
        assertThat(results).extracting(DocumentChunk::getId).containsExactly(close.getId(), medium.getId());
    }

    @Test
    void findNearestByDocumentId_neverReturnsChunksFromAnotherDocument() {
        UUID documentA = UUID.randomUUID();
        UUID documentB = UUID.randomUUID();
        // A1 has weaker similarity to the query than B1, but belongs to document A.
        DocumentChunk a1 = persistChunk(documentA, 0, "a1-weaker-similarity", fortyFiveDegrees());
        // B1 has stronger similarity to the query, but belongs to a different document.
        DocumentChunk b1 = persistChunk(documentB, 0, "b1-stronger-similarity", nearlyAligned());

        List<DocumentChunk> results = documentChunkRepository.findNearestByDocumentId(documentA, axisAligned(), 10);

        assertThat(results).extracting(DocumentChunk::getId).containsExactly(a1.getId());
        assertThat(results).extracting(DocumentChunk::getId).doesNotContain(b1.getId());
        assertThat(results).allMatch(chunk -> chunk.getDocumentId().equals(documentA));
    }

    @Test
    void findNearestByDocumentId_documentWithNoChunks_returnsEmptyList() {
        UUID documentWithNoChunks = UUID.randomUUID();

        List<DocumentChunk> results = documentChunkRepository.findNearestByDocumentId(documentWithNoChunks, axisAligned(), 5);

        assertThat(results).isEmpty();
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

    /** The query vector: [1, 0, 0, ...]. */
    private static float[] axisAligned() {
        float[] vector = new float[1536];
        vector[0] = 1f;
        return vector;
    }

    /** Nearly identical direction to the query: cosine distance close to 0. */
    private static float[] nearlyAligned() {
        float[] vector = new float[1536];
        vector[0] = 0.99f;
        vector[1] = 0.01f;
        return vector;
    }

    /** 45 degrees from the query: cosine distance ~0.29. */
    private static float[] fortyFiveDegrees() {
        float[] vector = new float[1536];
        vector[0] = 1f;
        vector[1] = 1f;
        return vector;
    }

    /** 90 degrees from the query: cosine distance 1.0. */
    private static float[] orthogonal() {
        float[] vector = new float[1536];
        vector[1] = 1f;
        return vector;
    }

    /** 180 degrees from the query: cosine distance 2.0 (maximum). */
    private static float[] opposite() {
        float[] vector = new float[1536];
        vector[0] = -1f;
        return vector;
    }
}
