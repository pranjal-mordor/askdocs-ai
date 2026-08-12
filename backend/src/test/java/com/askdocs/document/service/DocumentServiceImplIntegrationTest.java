package com.askdocs.document.service;

import com.askdocs.document.dto.DocumentResponse;
import com.askdocs.document.entity.Document;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.entity.DocumentStatus;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.document.repository.DocumentRepository;
import com.askdocs.document.storage.DocumentStorage;
import com.askdocs.exception.DocumentNotFoundException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Proves document list/get/delete against a real PostgreSQL + pgvector instance and the real
 * LocalFileSystemDocumentStorage (backed by a temp directory), in particular that DELETE removes
 * the Document row, all of its DocumentChunk rows (embeddings included), and the physical stored
 * file - since DocumentChunk.documentId is a plain UUID with no DB-level FK/cascade, and storage
 * cleanup is a separate, non-transactional step the service must perform explicitly. Requires a
 * real PostgreSQL + pgvector instance (see docker-compose.yml); skips cleanly if unreachable.
 */
@SpringBootTest
@Transactional
class DocumentServiceImplIntegrationTest {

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
    private DocumentStorage documentStorage;

    @Autowired
    private EntityManager entityManager;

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

    @Test
    void listDocuments_returnsPersistedDocuments() {
        Document document = persistDocumentWithStoredFile();

        List<DocumentResponse> responses = documentService.listDocuments();

        assertThat(responses).extracting(DocumentResponse::id).contains(document.getId());
    }

    @Test
    void getDocument_existingDocument_returnsMetadata() {
        Document document = persistDocumentWithStoredFile();
        entityManager.clear();

        DocumentResponse response = documentService.getDocument(document.getId());

        assertThat(response.id()).isEqualTo(document.getId());
        assertThat(response.originalFilename()).isEqualTo(document.getOriginalFilename());
        assertThat(response.status()).isEqualTo(DocumentStatus.READY);
    }

    @Test
    void getDocument_missingDocument_throwsDocumentNotFound() {
        assertThatThrownBy(() -> documentService.getDocument(UUID.randomUUID()))
                .isInstanceOf(DocumentNotFoundException.class);
    }

    @Test
    void deleteDocument_removesDocumentRowChunksEmbeddingsAndStoredFile() {
        Document document = persistDocumentWithStoredFile();
        DocumentChunk chunkOne = persistChunk(document.getId(), 0);
        DocumentChunk chunkTwo = persistChunk(document.getId(), 1);
        Path storedFile = storageDir.resolve(document.getStorageKey());
        assertThat(storedFile).exists();
        entityManager.clear();

        documentService.deleteDocument(document.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(documentRepository.findById(document.getId())).isEmpty();
        assertThat(documentChunkRepository.findById(chunkOne.getId())).isEmpty();
        assertThat(documentChunkRepository.findById(chunkTwo.getId())).isEmpty();
        assertThat(documentChunkRepository.findByDocumentIdOrderByChunkIndex(document.getId())).isEmpty();
        assertThat(storedFile).doesNotExist();
    }

    @Test
    void deleteDocument_storedFileAlreadyMissing_stillDeletesDocumentSuccessfully() {
        Document document = persistDocumentWithStoredFile();
        Path storedFile = storageDir.resolve(document.getStorageKey());
        documentStorage.delete(document.getStorageKey());
        assertThat(storedFile).doesNotExist();
        entityManager.clear();

        documentService.deleteDocument(document.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(documentRepository.findById(document.getId())).isEmpty();
    }

    @Test
    void deleteDocument_missingDocument_throwsDocumentNotFound() {
        assertThatThrownBy(() -> documentService.deleteDocument(UUID.randomUUID()))
                .isInstanceOf(DocumentNotFoundException.class);
    }

    private Document persistDocumentWithStoredFile() {
        Instant now = Instant.now();
        Document document = new Document();
        document.setOriginalFilename("report.pdf");
        document.setContentType("application/pdf");
        document.setFileSize(2048L);
        document.setPageCount(2);
        document.setStatus(DocumentStatus.READY);
        document.setUploadedAt(now);
        document.setUpdatedAt(now);
        Document saved = documentRepository.saveAndFlush(document);

        String storageKey = documentStorage.store(saved.getId(),
                new ByteArrayInputStream("stored file content".getBytes(StandardCharsets.UTF_8)));
        saved.setStorageKey(storageKey);
        return documentRepository.saveAndFlush(saved);
    }

    private DocumentChunk persistChunk(UUID documentId, int chunkIndex) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(documentId);
        chunk.setChunkIndex(chunkIndex);
        chunk.setText("chunk text " + chunkIndex);
        chunk.setTokenCount(3);
        chunk.setEmbedding(deterministicEmbedding());
        chunk.setCreatedAt(Instant.now());
        return documentChunkRepository.saveAndFlush(chunk);
    }

    private static float[] deterministicEmbedding() {
        float[] vector = new float[1536];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) Math.sin(i) * 0.5f;
        }
        return vector;
    }
}
