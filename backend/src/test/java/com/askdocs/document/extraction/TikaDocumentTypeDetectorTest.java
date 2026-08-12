package com.askdocs.document.extraction;

import com.askdocs.exception.UnsupportedDocumentTypeException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TikaDocumentTypeDetectorTest {

    private final TikaDocumentTypeDetector detector = new TikaDocumentTypeDetector();

    @Test
    void detect_pdf_isAccepted() throws IOException {
        assertThat(detector.detect("sample.pdf", readFixture("sample.pdf"))).isEqualTo(SupportedDocumentType.PDF);
    }

    @Test
    void detect_docx_isAccepted() throws IOException {
        assertThat(detector.detect("sample.docx", readFixture("sample.docx"))).isEqualTo(SupportedDocumentType.DOCX);
    }

    @Test
    void detect_txt_isAccepted() throws IOException {
        assertThat(detector.detect("sample.txt", readFixture("sample.txt"))).isEqualTo(SupportedDocumentType.TXT);
    }

    @Test
    void detect_markdown_isAccepted() throws IOException {
        assertThat(detector.detect("sample.md", readFixture("sample.md"))).isEqualTo(SupportedDocumentType.MARKDOWN);
    }

    @Test
    void detect_unsupportedType_isRejected() {
        byte[] pngMagicBytes = new byte[] {
                (byte) 0x89, 'P', 'N', 'G', (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A
        };

        assertThatThrownBy(() -> detector.detect("image.png", pngMagicBytes))
                .isInstanceOf(UnsupportedDocumentTypeException.class);
    }

    @Test
    void detect_markdownExtensionWithBinaryContent_isRejected() {
        byte[] pngMagicBytes = new byte[] {
                (byte) 0x89, 'P', 'N', 'G', (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A
        };

        assertThatThrownBy(() -> detector.detect("spoofed.md", pngMagicBytes))
                .isInstanceOf(UnsupportedDocumentTypeException.class);
    }

    private byte[] readFixture(String filename) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("documents/" + filename)) {
            return in.readAllBytes();
        }
    }
}
