package com.askdocs.document.storage;

import java.io.InputStream;
import java.util.UUID;

public interface DocumentStorage {

    String store(UUID documentId, InputStream content);

    InputStream retrieve(String storageKey);

    /**
     * Deletes the stored bytes for the given storage key. Deleting an already-missing file is not
     * an error - the desired end state ("no stored file") is already satisfied.
     */
    void delete(String storageKey);
}
