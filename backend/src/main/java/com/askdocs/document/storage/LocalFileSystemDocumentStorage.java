package com.askdocs.document.storage;

import com.askdocs.exception.DocumentProcessingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Component
public class LocalFileSystemDocumentStorage implements DocumentStorage {

    private final Path baseDirectory;

    public LocalFileSystemDocumentStorage(@Value("${askdocs.storage.local.base-path}") String basePath) {
        this.baseDirectory = Path.of(basePath).toAbsolutePath().normalize();
    }

    @Override
    public String store(UUID documentId, InputStream content) {
        try {
            Files.createDirectories(baseDirectory);
            String storageKey = documentId.toString();
            Files.copy(content, resolve(storageKey), StandardCopyOption.REPLACE_EXISTING);
            return storageKey;
        } catch (IOException e) {
            throw new DocumentProcessingException("Failed to store document bytes.", e);
        }
    }

    @Override
    public InputStream retrieve(String storageKey) {
        try {
            return Files.newInputStream(resolve(storageKey));
        } catch (IOException e) {
            throw new DocumentProcessingException("Failed to retrieve document bytes.", e);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (IOException e) {
            throw new DocumentProcessingException("Failed to delete document bytes.", e);
        }
    }

    private Path resolve(String storageKey) {
        Path target = baseDirectory.resolve(storageKey).normalize();
        if (!target.startsWith(baseDirectory)) {
            throw new DocumentProcessingException("Invalid storage key: " + storageKey, null);
        }
        return target;
    }
}
