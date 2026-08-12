package com.askdocs.document.dto;

import com.askdocs.document.entity.DocumentStatus;

import java.util.UUID;

public record UploadDocumentResponse(UUID documentId, DocumentStatus status) {
}
