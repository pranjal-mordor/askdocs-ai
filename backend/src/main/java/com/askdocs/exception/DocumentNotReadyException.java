package com.askdocs.exception;

public class DocumentNotReadyException extends RuntimeException {

    public DocumentNotReadyException(String message) {
        super(message);
    }
}
