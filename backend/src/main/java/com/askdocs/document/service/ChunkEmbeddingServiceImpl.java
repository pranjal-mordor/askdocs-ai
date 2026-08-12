package com.askdocs.document.service;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.exception.DocumentProcessingException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChunkEmbeddingServiceImpl implements ChunkEmbeddingService {

    private static final int EXPECTED_DIMENSIONS = 1536;

    private final EmbeddingClient embeddingClient;
    private final DocumentChunkRepository documentChunkRepository;

    public ChunkEmbeddingServiceImpl(EmbeddingClient embeddingClient, DocumentChunkRepository documentChunkRepository) {
        this.embeddingClient = embeddingClient;
        this.documentChunkRepository = documentChunkRepository;
    }

    @Override
    public void embedAndPersist(List<DocumentChunk> chunks) {
        if (chunks.isEmpty()) {
            return;
        }

        List<String> texts = chunks.stream().map(DocumentChunk::getText).toList();
        List<float[]> embeddings = embeddingClient.embed(texts);

        if (embeddings.size() != chunks.size()) {
            throw new DocumentProcessingException(
                    "Embedding client returned " + embeddings.size() + " embeddings for " + chunks.size()
                            + " chunks.", null);
        }

        for (int i = 0; i < chunks.size(); i++) {
            float[] embedding = embeddings.get(i);
            if (embedding.length != EXPECTED_DIMENSIONS) {
                throw new DocumentProcessingException(
                        "Embedding for chunk index " + i + " has " + embedding.length + " dimensions; expected "
                                + EXPECTED_DIMENSIONS + ".", null);
            }
            chunks.get(i).setEmbedding(embedding);
        }

        try {
            documentChunkRepository.saveAll(chunks);
        } catch (DataAccessException e) {
            throw new DocumentProcessingException("Failed to persist document chunks.", e);
        }
    }
}
