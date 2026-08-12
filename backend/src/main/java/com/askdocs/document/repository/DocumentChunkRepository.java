package com.askdocs.document.repository;

import com.askdocs.document.entity.DocumentChunk;
import com.pgvector.PGvector;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, UUID> {

    List<DocumentChunk> findByDocumentIdOrderByChunkIndex(UUID documentId);

    void deleteByDocumentId(UUID documentId);

    default List<DocumentChunk> findNearestByDocumentId(UUID documentId, float[] queryEmbedding, int topK) {
        return findNearestByDocumentId(documentId, new PGvector(queryEmbedding).getValue(), topK);
    }

    @Query(value = "SELECT * FROM document_chunks WHERE document_id = :documentId "
            + "ORDER BY embedding <=> CAST(:queryEmbeddingLiteral AS vector) ASC LIMIT :topK",
            nativeQuery = true)
    List<DocumentChunk> findNearestByDocumentId(@Param("documentId") UUID documentId,
                                                 @Param("queryEmbeddingLiteral") String queryEmbeddingLiteral,
                                                 @Param("topK") int topK);
}
