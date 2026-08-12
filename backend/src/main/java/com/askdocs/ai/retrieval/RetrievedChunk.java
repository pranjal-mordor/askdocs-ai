package com.askdocs.ai.retrieval;

import java.util.UUID;

public record RetrievedChunk(UUID chunkId, UUID documentId, Integer pageNumber, Integer chunkIndex, String text) {
}
