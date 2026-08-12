package com.askdocs.ai.retrieval;

import java.util.List;
import java.util.UUID;

public interface RetrievalService {

    List<RetrievedChunk> retrieve(UUID documentId, float[] queryEmbedding, int topK);

    List<RetrievedChunk> retrieve(UUID documentId, String question, int topK);
}
