package com.askdocs.document.service;

import com.askdocs.document.dto.DocumentResponse;
import com.askdocs.document.dto.UploadDocumentResponse;

import java.util.List;
import java.util.UUID;

public interface DocumentService {

    UploadDocumentResponse uploadDocument(UploadDocumentCommand command);

    /**
     * Throws DocumentNotFoundException if no document exists with the given id, or
     * DocumentNotReadyException if the document exists but its status is not READY.
     */
    void requireReady(UUID documentId);

    List<DocumentResponse> listDocuments();

    /**
     * Throws DocumentNotFoundException if no document exists with the given id.
     */
    DocumentResponse getDocument(UUID documentId);

    /**
     * Deletes the document and all of its associated chunks/embeddings atomically.
     * Throws DocumentNotFoundException if no document exists with the given id.
     */
    void deleteDocument(UUID documentId);
}
