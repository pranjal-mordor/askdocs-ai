package com.askdocs.document.extraction;

import com.askdocs.exception.UnsupportedDocumentTypeException;
import org.apache.tika.Tika;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class TikaDocumentTypeDetector implements DocumentTypeDetector {

    private static final String MIME_PDF = "application/pdf";
    private static final String MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String MIME_TEXT_PLAIN = "text/plain";
    private static final String MIME_TEXT_PREFIX = "text/";

    private final Tika tika = new Tika();

    @Override
    public SupportedDocumentType detect(String originalFilename, byte[] content) {
        String detectedMimeType = tika.detect(content, originalFilename);

        if (MIME_PDF.equals(detectedMimeType)) {
            return SupportedDocumentType.PDF;
        }
        if (MIME_DOCX.equals(detectedMimeType)) {
            return SupportedDocumentType.DOCX;
        }
        // Tika does not report a single stable MIME type for Markdown (e.g. text/x-web-markdown),
        // so Markdown is recognized by extension as long as the detected content is text-family.
        if (hasMarkdownExtension(originalFilename) && isTextFamily(detectedMimeType)) {
            return SupportedDocumentType.MARKDOWN;
        }
        if (MIME_TEXT_PLAIN.equals(detectedMimeType)) {
            return SupportedDocumentType.TXT;
        }

        throw new UnsupportedDocumentTypeException("Unsupported document type: " + detectedMimeType);
    }

    private boolean isTextFamily(String mimeType) {
        return mimeType != null && mimeType.startsWith(MIME_TEXT_PREFIX);
    }

    private boolean hasMarkdownExtension(String originalFilename) {
        if (originalFilename == null) {
            return false;
        }
        String lowerCaseFilename = originalFilename.toLowerCase(Locale.ROOT);
        return lowerCaseFilename.endsWith(".md") || lowerCaseFilename.endsWith(".markdown");
    }
}
