package com.askdocs.document.repository;

import com.askdocs.document.entity.DocumentChunk;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Proves the real round trip: float[] -> Hibernate -> JDBC -> PostgreSQL vector(1536) -> JDBC -> Hibernate -> float[].
 * Requires a real PostgreSQL + pgvector instance (see docker-compose.yml). No mocking, no H2, no in-memory substitute.
 * Skips cleanly (does not fail) if that database is not reachable.
 */
@SpringBootTest
@Transactional
class DocumentChunkRepositoryIntegrationTest {

    private static final String DB_URL = System.getenv().getOrDefault("ASKDOCS_DB_URL", "jdbc:postgresql://localhost:5432/askdocs");
    private static final String DB_USERNAME = System.getenv().getOrDefault("ASKDOCS_DB_USERNAME", "askdocs");
    private static final String DB_PASSWORD = System.getenv("ASKDOCS_DB_PASSWORD");

    @Autowired
    private DocumentChunkRepository documentChunkRepository;

    @Autowired
    private EntityManager entityManager;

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
    void embeddingRoundTripsThroughPostgresVectorColumn() {
        UUID documentId = UUID.randomUUID();
        float[] embedding = deterministicEmbedding();

        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(documentId);
        chunk.setPageNumber(3);
        chunk.setChunkIndex(7);
        chunk.setText("round-trip verification text");
        chunk.setTokenCount(6);
        chunk.setEmbedding(embedding);
        chunk.setCreatedAt(Instant.now());

        DocumentChunk saved = documentChunkRepository.saveAndFlush(chunk);
        UUID savedId = saved.getId();

        entityManager.clear();

        Optional<DocumentChunk> reloaded = documentChunkRepository.findById(savedId);

        assertThat(reloaded).isPresent();
        DocumentChunk result = reloaded.get();
        assertThat(result.getId()).isEqualTo(savedId);
        assertThat(result.getDocumentId()).isEqualTo(documentId);
        assertThat(result.getText()).isEqualTo("round-trip verification text");
        assertThat(result.getPageNumber()).isEqualTo(3);
        assertThat(result.getChunkIndex()).isEqualTo(7);
        assertThat(result.getTokenCount()).isEqualTo(6);
        assertThat(result.getEmbedding()).hasSize(1536);
        assertThat(result.getEmbedding()).containsExactly(embedding, org.assertj.core.data.Offset.offset(1e-4f));

        documentChunkRepository.delete(result);
        documentChunkRepository.flush();
        entityManager.clear();

        assertThat(documentChunkRepository.findById(savedId)).isEmpty();
    }

    @Test
    void textField_persistsChunkTextAtApprovedMaximumChunkLength() {
        UUID documentId = UUID.randomUUID();
        // 1200 chars matches TextSplitter.MAX_CHUNK_SIZE, the approved V1 chunking maximum, and
        // exceeds the varchar(255) that Hibernate's default String mapping would otherwise apply.
        String maxLengthText = "A".repeat(1200);

        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(documentId);
        chunk.setPageNumber(1);
        chunk.setChunkIndex(0);
        chunk.setText(maxLengthText);
        chunk.setTokenCount(300);
        chunk.setEmbedding(deterministicEmbedding());
        chunk.setCreatedAt(Instant.now());

        DocumentChunk saved = documentChunkRepository.saveAndFlush(chunk);
        UUID savedId = saved.getId();

        entityManager.clear();

        Optional<DocumentChunk> reloaded = documentChunkRepository.findById(savedId);

        assertThat(reloaded).isPresent();
        assertThat(reloaded.get().getText()).hasSize(1200);
        assertThat(reloaded.get().getText()).isEqualTo(maxLengthText);

        documentChunkRepository.delete(reloaded.get());
        documentChunkRepository.flush();
        entityManager.clear();

        assertThat(documentChunkRepository.findById(savedId)).isEmpty();
    }

    private float[] deterministicEmbedding() {
        float[] vector = new float[1536];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) Math.sin(i) * 0.5f;
        }
        return vector;
    }
}
