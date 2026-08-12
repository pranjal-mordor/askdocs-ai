package com.askdocs.document.extraction;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

class PdfBoxTextExtractorTest {

    private final PdfBoxTextExtractor extractor = new PdfBoxTextExtractor();

    @Test
    void extract_pdf_preservesPageBoundariesAndPageCount() throws IOException {
        ExtractedDocument result = extractor.extract(readFixture("sample.pdf"));

        assertThat(result.pageCount()).isEqualTo(2);
        assertThat(result.pages()).hasSize(2);
        assertThat(result.pages().get(0)).contains("PDF_FIXTURE_MARKER").contains("page one");
        assertThat(result.pages().get(1)).contains("PDF_FIXTURE_MARKER").contains("page two");
        assertThat(result.text()).contains("page one").contains("page two");
    }

    private byte[] readFixture(String filename) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("documents/" + filename)) {
            return in.readAllBytes();
        }
    }
}
