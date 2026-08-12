package com.askdocs.document.storage;

import com.askdocs.exception.DocumentProcessingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileSystemDocumentStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void storeAndRetrieve_roundTripsBytes() throws Exception {
        LocalFileSystemDocumentStorage storage = new LocalFileSystemDocumentStorage(tempDir.toString());
        byte[] content = "hello world".getBytes(StandardCharsets.UTF_8);
        UUID documentId = UUID.randomUUID();

        String storageKey = storage.store(documentId, new ByteArrayInputStream(content));

        assertThat(storageKey).isEqualTo(documentId.toString());
        try (InputStream retrieved = storage.retrieve(storageKey)) {
            assertThat(retrieved.readAllBytes()).isEqualTo(content);
        }
    }

    @Test
    void retrieve_rejectsPathTraversalAttempt() {
        LocalFileSystemDocumentStorage storage = new LocalFileSystemDocumentStorage(tempDir.toString());

        assertThatThrownBy(() -> storage.retrieve("../../outside.txt"))
                .isInstanceOf(DocumentProcessingException.class);
    }

    @Test
    void delete_existingFile_removesIt() {
        LocalFileSystemDocumentStorage storage = new LocalFileSystemDocumentStorage(tempDir.toString());
        UUID documentId = UUID.randomUUID();
        String storageKey = storage.store(documentId, new ByteArrayInputStream("content".getBytes(StandardCharsets.UTF_8)));
        assertThat(tempDir.resolve(storageKey)).exists();

        storage.delete(storageKey);

        assertThat(tempDir.resolve(storageKey)).doesNotExist();
    }

    @Test
    void delete_missingFile_doesNotThrow() {
        LocalFileSystemDocumentStorage storage = new LocalFileSystemDocumentStorage(tempDir.toString());

        storage.delete(UUID.randomUUID().toString());
    }
}
