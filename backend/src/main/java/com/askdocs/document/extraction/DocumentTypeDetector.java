package com.askdocs.document.extraction;

public interface DocumentTypeDetector {

    SupportedDocumentType detect(String originalFilename, byte[] content);
}
