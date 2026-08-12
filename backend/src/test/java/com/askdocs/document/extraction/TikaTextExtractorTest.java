package com.askdocs.document.extraction;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

class TikaTextExtractorTest {

    private final TikaTextExtractor extractor = new TikaTextExtractor();

    @Test
    void extract_txt_returnsFullTextWithNoPageCount() throws IOException {
        ExtractedDocument result = extractor.extract(readFixture("sample.txt"));

        assertThat(result.text()).contains("TXT_FIXTURE_MARKER");
        assertThat(result.pageCount()).isNull();
        assertThat(result.pages()).isNull();
    }

    @Test
    void extract_markdown_returnsFullTextWithNoPageCount() throws IOException {
        ExtractedDocument result = extractor.extract(readFixture("sample.md"));

        assertThat(result.text()).contains("MARKDOWN_FIXTURE_MARKER");
        assertThat(result.pageCount()).isNull();
    }

    @Test
    void extract_docx_returnsFullTextWithNoPageCount() throws IOException {
        ExtractedDocument result = extractor.extract(readFixture("sample.docx"));

        assertThat(result.text()).contains("DOCX_FIXTURE_MARKER");
        assertThat(result.pageCount()).isNull();
    }

    private byte[] readFixture(String filename) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("documents/" + filename)) {
            return in.readAllBytes();
        }
    }
}
