package com.askdocs.document.extraction;

public interface TextExtractor {

    ExtractedDocument extract(SupportedDocumentType type, byte[] content);
}
