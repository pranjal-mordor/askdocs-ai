package com.askdocs.document.extraction;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

class TextExtractorImplTest {

    private final TextExtractor textExtractor = new TextExtractorImpl(new TikaTextExtractor(), new PdfBoxTextExtractor());

    @Test
    void extract_markdown_flagsResultAsMarkdown() throws IOException {
        ExtractedDocument extracted = textExtractor.extract(SupportedDocumentType.MARKDOWN, readFixture("sample.md"));

        assertThat(extracted.markdown()).isTrue();
        assertThat(extracted.text()).startsWith("# Sample Markdown Fixture");
    }

    @Test
    void extract_txt_doesNotFlagResultAsMarkdown() throws IOException {
        ExtractedDocument extracted = textExtractor.extract(SupportedDocumentType.TXT, readFixture("sample.txt"));

        assertThat(extracted.markdown()).isFalse();
    }

    @Test
    void extract_docx_doesNotFlagResultAsMarkdown() throws IOException {
        ExtractedDocument extracted = textExtractor.extract(SupportedDocumentType.DOCX, readFixture("sample.docx"));

        assertThat(extracted.markdown()).isFalse();
    }

    @Test
    void extract_pdf_doesNotFlagResultAsMarkdown() throws IOException {
        ExtractedDocument extracted = textExtractor.extract(SupportedDocumentType.PDF, readFixture("sample.pdf"));

        assertThat(extracted.markdown()).isFalse();
        assertThat(extracted.pageCount()).isEqualTo(2);
    }

    private byte[] readFixture(String filename) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("documents/" + filename)) {
            return in.readAllBytes();
        }
    }
}
