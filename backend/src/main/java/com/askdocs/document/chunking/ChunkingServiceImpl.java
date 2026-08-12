package com.askdocs.document.chunking;

import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.extraction.ExtractedDocument;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ChunkingServiceImpl implements ChunkingService {

    private final MarkdownSectionSplitter markdownSectionSplitter;
    private final TextSplitter textSplitter;

    public ChunkingServiceImpl(MarkdownSectionSplitter markdownSectionSplitter, TextSplitter textSplitter) {
        this.markdownSectionSplitter = markdownSectionSplitter;
        this.textSplitter = textSplitter;
    }

    @Override
    public List<DocumentChunk> chunk(UUID documentId, ExtractedDocument extractedDocument) {
        List<DocumentChunk> chunks = new ArrayList<>();
        int chunkIndex = 0;

        if (extractedDocument.pages() != null) {
            int pageNumber = 1;
            for (String pageText : extractedDocument.pages()) {
                for (String chunkText : textSplitter.split(pageText)) {
                    chunks.add(newChunk(documentId, pageNumber, chunkIndex++, chunkText));
                }
                pageNumber++;
            }
        } else if (extractedDocument.markdown()) {
            for (String section : markdownSectionSplitter.split(extractedDocument.text())) {
                for (String chunkText : textSplitter.split(section)) {
                    chunks.add(newChunk(documentId, null, chunkIndex++, chunkText));
                }
            }
        } else {
            for (String chunkText : textSplitter.split(extractedDocument.text())) {
                chunks.add(newChunk(documentId, null, chunkIndex++, chunkText));
            }
        }

        return chunks;
    }

    private DocumentChunk newChunk(UUID documentId, Integer pageNumber, int chunkIndex, String text) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(documentId);
        chunk.setPageNumber(pageNumber);
        chunk.setChunkIndex(chunkIndex);
        chunk.setText(text);
        chunk.setTokenCount((int) Math.ceil(text.length() / 4.0));
        chunk.setCreatedAt(Instant.now());
        return chunk;
    }
}
