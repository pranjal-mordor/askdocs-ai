package com.askdocs.document.chunking;

import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.extraction.ExtractedDocument;

import java.util.List;
import java.util.UUID;

public interface ChunkingService {

    List<DocumentChunk> chunk(UUID documentId, ExtractedDocument extractedDocument);
}
