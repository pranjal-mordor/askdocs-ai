package com.askdocs.document.chunking;

import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.extraction.ExtractedDocument;
import com.askdocs.document.extraction.PdfBoxTextExtractor;
import com.askdocs.document.extraction.SupportedDocumentType;
import com.askdocs.document.extraction.TextExtractor;
import com.askdocs.document.extraction.TextExtractorImpl;
import com.askdocs.document.extraction.TikaTextExtractor;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ChunkingServiceImplTest {

    private final ChunkingService chunkingService = new ChunkingServiceImpl(new MarkdownSectionSplitter(), new TextSplitter());
    private final TextExtractor textExtractor = new TextExtractorImpl(new TikaTextExtractor(), new PdfBoxTextExtractor());

    @Test
    void chunk_pdfPages_assignsPageNumbersAndGlobalChunkIndex_andSkipsEmptyPages() {
        UUID documentId = UUID.randomUUID();
        String page1 = "a".repeat(1500);
        String page2 = "short page two content";
        String page3 = "   ";

        ExtractedDocument extracted = ExtractedDocument.ofPages(List.of(page1, page2, page3));

        List<DocumentChunk> chunks = chunkingService.chunk(documentId, extracted);

        assertThat(chunks).hasSize(3);
        assertThat(chunks.get(0).getPageNumber()).isEqualTo(1);
        assertThat(chunks.get(1).getPageNumber()).isEqualTo(1);
        assertThat(chunks.get(2).getPageNumber()).isEqualTo(2);

        assertThat(chunks).extracting(DocumentChunk::getChunkIndex).containsExactly(0, 1, 2);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.getDocumentId()).isEqualTo(documentId));
    }

    @Test
    void chunk_flatText_pageNumberIsNullAndChunkIndexIsSequential() {
        UUID documentId = UUID.randomUUID();
        String text = "a".repeat(1500);

        ExtractedDocument extracted = ExtractedDocument.of(text);

        List<DocumentChunk> chunks = chunkingService.chunk(documentId, extracted);

        assertThat(chunks.size()).isGreaterThanOrEqualTo(2);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.getPageNumber()).isNull());
        assertThat(chunks).extracting(DocumentChunk::getChunkIndex).containsExactly(0, 1);
    }

    @Test
    void chunk_markdownHeadings_splitAtSectionBoundaries() {
        UUID documentId = UUID.randomUUID();
        String text = "# Heading One\ncontent one\n## Heading Two\ncontent two";

        ExtractedDocument extracted = ExtractedDocument.of(text).asMarkdown();

        List<DocumentChunk> chunks = chunkingService.chunk(documentId, extracted);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).getText()).startsWith("# Heading One").contains("content one");
        assertThat(chunks.get(1).getText()).startsWith("## Heading Two").contains("content two");
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.getPageNumber()).isNull());
        assertThat(chunks).extracting(DocumentChunk::getChunkIndex).containsExactly(0, 1);
    }

    @Test
    void chunk_flatTextNotFlaggedAsMarkdown_hashLinesAreNotTreatedAsHeadings() {
        UUID documentId = UUID.randomUUID();
        String text = "# not a real heading\ncontent one\n## also not a heading\ncontent two";

        ExtractedDocument extracted = ExtractedDocument.of(text);
        assertThat(extracted.markdown()).isFalse();

        List<DocumentChunk> chunks = chunkingService.chunk(documentId, extracted);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getText()).isEqualTo(text);
    }

    @Test
    void chunk_tokenCount_isCeilingOfCharacterLengthOverFour() {
        UUID documentId = UUID.randomUUID();
        String text = "twenty characters!!!";
        assertThat(text).hasSize(20);

        List<DocumentChunk> chunks = chunkingService.chunk(documentId, ExtractedDocument.of(text));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getTokenCount()).isEqualTo(5);
    }

    @Test
    void chunk_emptyOrBlankExtractedDocument_producesNoChunks() {
        UUID documentId = UUID.randomUUID();

        assertThat(chunkingService.chunk(documentId, ExtractedDocument.of(""))).isEmpty();
        assertThat(chunkingService.chunk(documentId, ExtractedDocument.of("   "))).isEmpty();
        assertThat(chunkingService.chunk(documentId, ExtractedDocument.ofPages(List.of("", "   ")))).isEmpty();
    }

    @Test
    void chunk_realPdfFixture_producesPageAwareChunks() throws IOException {
        byte[] content = readFixture("sample.pdf");
        ExtractedDocument extracted = new PdfBoxTextExtractor().extract(content);
        UUID documentId = UUID.randomUUID();

        List<DocumentChunk> chunks = chunkingService.chunk(documentId, extracted);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.getPageNumber()).isIn(1, 2));
        assertThat(chunks).extracting(DocumentChunk::getChunkIndex)
                .containsExactlyElementsOf(IntStream.range(0, chunks.size()).boxed().toList());
        assertThat(chunks.stream().map(DocumentChunk::getText)).anyMatch(text -> text.contains("PDF_FIXTURE_MARKER"));
    }

    @Test
    void chunk_realTxtFixture_pageNumberIsNullAndNotTreatedAsMarkdown() throws IOException {
        byte[] content = readFixture("sample.txt");
        ExtractedDocument extracted = textExtractor.extract(SupportedDocumentType.TXT, content);
        assertThat(extracted.markdown()).isFalse();

        List<DocumentChunk> chunks = chunkingService.chunk(UUID.randomUUID(), extracted);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.getPageNumber()).isNull());
        assertThat(chunks.stream().map(DocumentChunk::getText)).anyMatch(text -> text.contains("TXT_FIXTURE_MARKER"));
    }

    @Test
    void chunk_realDocxFixture_pageNumberIsNullAndNotTreatedAsMarkdown() throws IOException {
        byte[] content = readFixture("sample.docx");
        ExtractedDocument extracted = textExtractor.extract(SupportedDocumentType.DOCX, content);
        assertThat(extracted.markdown()).isFalse();

        List<DocumentChunk> chunks = chunkingService.chunk(UUID.randomUUID(), extracted);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.getPageNumber()).isNull());
        assertThat(chunks.stream().map(DocumentChunk::getText)).anyMatch(text -> text.contains("DOCX_FIXTURE_MARKER"));
    }

    @Test
    void chunk_realMarkdownFixture_headingSurvivesAndPageNumberIsNull() throws IOException {
        byte[] content = readFixture("sample.md");
        ExtractedDocument extracted = textExtractor.extract(SupportedDocumentType.MARKDOWN, content);
        assertThat(extracted.markdown()).isTrue();

        List<DocumentChunk> chunks = chunkingService.chunk(UUID.randomUUID(), extracted);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.getPageNumber()).isNull());
        assertThat(chunks.get(0).getText()).startsWith("# Sample Markdown Fixture");
        assertThat(chunks.stream().map(DocumentChunk::getText)).anyMatch(text -> text.contains("MARKDOWN_FIXTURE_MARKER"));
    }

    private byte[] readFixture(String filename) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("documents/" + filename)) {
            return in.readAllBytes();
        }
    }
}
