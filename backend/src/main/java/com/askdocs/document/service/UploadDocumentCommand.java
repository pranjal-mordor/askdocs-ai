package com.askdocs.document.service;

public record UploadDocumentCommand(String originalFilename, String contentType, long fileSize, byte[] content) {
}
