package com.askdocs.document.service;

import com.askdocs.document.entity.DocumentChunk;

import java.util.List;

public interface ChunkEmbeddingService {

    void embedAndPersist(List<DocumentChunk> chunks);
}
