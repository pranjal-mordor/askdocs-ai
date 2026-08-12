package com.askdocs.document.dto;

import com.askdocs.document.entity.DocumentStatus;

import java.time.Instant;
import java.util.UUID;

public record DocumentResponse(UUID id, String originalFilename, String contentType, Long fileSize,
                                Integer pageCount, DocumentStatus status, Instant uploadedAt, Instant updatedAt) {
}
