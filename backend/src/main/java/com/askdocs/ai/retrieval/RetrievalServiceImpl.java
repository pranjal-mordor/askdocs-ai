package com.askdocs.ai.retrieval;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.exception.InvalidRetrievalRequestException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class RetrievalServiceImpl implements RetrievalService {

    private static final int EXPECTED_DIMENSIONS = 1536;

    private final EmbeddingClient embeddingClient;
    private final DocumentChunkRepository documentChunkRepository;

    public RetrievalServiceImpl(EmbeddingClient embeddingClient, DocumentChunkRepository documentChunkRepository) {
        this.embeddingClient = embeddingClient;
        this.documentChunkRepository = documentChunkRepository;
    }

    @Override
    public List<RetrievedChunk> retrieve(UUID documentId, float[] queryEmbedding, int topK) {
        validateTopK(topK);
        validateDimensions(queryEmbedding);

        return documentChunkRepository.findNearestByDocumentId(documentId, queryEmbedding, topK).stream()
                .map(RetrievalServiceImpl::toRetrievedChunk)
                .toList();
    }

    @Override
    public List<RetrievedChunk> retrieve(UUID documentId, String question, int topK) {
        if (question == null || question.isBlank()) {
            throw new InvalidRetrievalRequestException("Question must not be blank.");
        }

        List<float[]> embeddings = embeddingClient.embed(List.of(question));
        if (embeddings.size() != 1) {
            throw new InvalidRetrievalRequestException(
                    "Expected exactly one embedding for the question, but got " + embeddings.size() + ".");
        }

        return retrieve(documentId, embeddings.get(0), topK);
    }

    private void validateTopK(int topK) {
        if (topK <= 0) {
            throw new InvalidRetrievalRequestException("topK must be positive, but was " + topK + ".");
        }
    }

    private void validateDimensions(float[] queryEmbedding) {
        int actualDimensions = queryEmbedding == null ? 0 : queryEmbedding.length;
        if (actualDimensions != EXPECTED_DIMENSIONS) {
            throw new InvalidRetrievalRequestException(
                    "Query embedding has " + actualDimensions + " dimensions; expected " + EXPECTED_DIMENSIONS + ".");
        }
    }

    private static RetrievedChunk toRetrievedChunk(DocumentChunk chunk) {
        return new RetrievedChunk(chunk.getId(), chunk.getDocumentId(), chunk.getPageNumber(),
                chunk.getChunkIndex(), chunk.getText());
    }
}
