package com.askdocs.document.service;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.document.dto.UploadDocumentResponse;
import com.askdocs.document.entity.Document;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.entity.DocumentStatus;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.document.repository.DocumentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Exercises the real ingestion pipeline end to end: fixture -> Tika/PDFBox extraction ->
 * ChunkingService -> deterministic test EmbeddingClient -> DocumentChunkRepository -> PostgreSQL.
 * The real OpenAiEmbeddingClient bean is replaced with a deterministic fake so this suite never
 * makes a real OpenAI call; everything else (storage, extraction, chunking, both repositories) is
 * the real production wiring against a real PostgreSQL + pgvector instance (see docker-compose.yml).
 * Skips cleanly (does not fail) if that database is not reachable.
 */
@SpringBootTest
class DocumentIngestionPersistenceIntegrationTest {

    private static final String DB_URL = System.getenv().getOrDefault("ASKDOCS_DB_URL", "jdbc:postgresql://localhost:5432/askdocs");
    private static final String DB_USERNAME = System.getenv().getOrDefault("ASKDOCS_DB_USERNAME", "askdocs");
    private static final String DB_PASSWORD = System.getenv("ASKDOCS_DB_PASSWORD");

    @TempDir
    static Path storageDir;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentChunkRepository documentChunkRepository;

    @Autowired
    private EntityManager entityManager;

    private UUID uploadedDocumentId;

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("askdocs.storage.local.base-path", () -> storageDir.toString());
    }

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
        if (uploadedDocumentId != null) {
            documentChunkRepository.findByDocumentIdOrderByChunkIndex(uploadedDocumentId)
                    .forEach(documentChunkRepository::delete);
            documentRepository.deleteById(uploadedDocumentId);
        }
    }

    @Test
    void uploadDocument_realPdfPipeline_reachesReadyWithPersistedEmbeddedChunks() throws IOException {
        byte[] content = readFixture("sample.pdf");
        UploadDocumentCommand command = new UploadDocumentCommand("sample.pdf", "application/pdf", content.length, content);

        UploadDocumentResponse response = documentService.uploadDocument(command);
        uploadedDocumentId = response.documentId();
        assertThat(response.status()).isEqualTo(DocumentStatus.READY);

        entityManager.clear();

        Optional<Document> saved = documentRepository.findById(uploadedDocumentId);
        assertThat(saved).isPresent();
        assertThat(saved.get().getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(saved.get().getPageCount()).isEqualTo(2);

        List<DocumentChunk> chunks = documentChunkRepository.findByDocumentIdOrderByChunkIndex(uploadedDocumentId);
        assertThat(chunks).isNotEmpty();

        for (int i = 0; i < chunks.size(); i++) {
            DocumentChunk chunk = chunks.get(i);
            assertThat(chunk.getChunkIndex()).isEqualTo(i);
            assertThat(chunk.getPageNumber()).isBetween(1, 2);
            assertThat(chunk.getEmbedding()).hasSize(1536);
            assertThat(chunk.getEmbedding())
                    .containsExactly(deterministicEmbedding(i), org.assertj.core.data.Offset.offset(1e-4f));
        }
    }

    private byte[] readFixture(String filename) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("documents/" + filename)) {
            return in.readAllBytes();
        }
    }

    private static float[] deterministicEmbedding(int seed) {
        float[] vector = new float[1536];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) Math.sin(seed + i) * 0.5f;
        }
        return vector;
    }

    @TestConfiguration
    static class DeterministicEmbeddingClientConfig {

        @Bean
        @Primary
        EmbeddingClient deterministicEmbeddingClient() {
            return texts -> {
                List<float[]> embeddings = new ArrayList<>(texts.size());
                for (int i = 0; i < texts.size(); i++) {
                    embeddings.add(deterministicEmbedding(i));
                }
                return embeddings;
            };
        }
    }
}
