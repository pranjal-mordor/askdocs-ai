package com.askdocs.document.extraction;

import org.springframework.stereotype.Service;

@Service
public class TextExtractorImpl implements TextExtractor {

    private final TikaTextExtractor tikaTextExtractor;
    private final PdfBoxTextExtractor pdfBoxTextExtractor;

    public TextExtractorImpl(TikaTextExtractor tikaTextExtractor, PdfBoxTextExtractor pdfBoxTextExtractor) {
        this.tikaTextExtractor = tikaTextExtractor;
        this.pdfBoxTextExtractor = pdfBoxTextExtractor;
    }

    @Override
    public ExtractedDocument extract(SupportedDocumentType type, byte[] content) {
        if (type == SupportedDocumentType.PDF) {
            return pdfBoxTextExtractor.extract(content);
        }
        ExtractedDocument extracted = tikaTextExtractor.extract(content);
        return type == SupportedDocumentType.MARKDOWN ? extracted.asMarkdown() : extracted;
    }
}
