package com.askdocs.exception;

public class InvalidDocumentUploadException extends RuntimeException {

    public InvalidDocumentUploadException(String message) {
        super(message);
    }
}
