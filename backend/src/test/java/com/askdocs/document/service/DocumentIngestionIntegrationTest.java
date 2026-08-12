package com.askdocs.document.service;

import com.askdocs.document.chunking.ChunkingServiceImpl;
import com.askdocs.document.chunking.MarkdownSectionSplitter;
import com.askdocs.document.chunking.TextSplitter;
import com.askdocs.document.dto.UploadDocumentResponse;
import com.askdocs.document.entity.Document;
import com.askdocs.document.entity.DocumentStatus;
import com.askdocs.document.extraction.PdfBoxTextExtractor;
import com.askdocs.document.extraction.TextExtractorImpl;
import com.askdocs.document.extraction.TikaDocumentTypeDetector;
import com.askdocs.document.extraction.TikaTextExtractor;
import com.askdocs.document.repository.DocumentChunkRepository;
import com.askdocs.document.repository.DocumentRepository;
import com.askdocs.document.storage.LocalFileSystemDocumentStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Exercises the real Tika/PDFBox extraction pipeline and local filesystem storage
 * through DocumentServiceImpl, without mocking the parser libraries themselves.
 * Only the repository is mocked, since no datasource is configured for this slice.
 */
@ExtendWith(MockitoExtension.class)
class DocumentIngestionIntegrationTest {

    @TempDir
    Path storageDir;

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private DocumentChunkRepository documentChunkRepository;

    @Mock
    private ChunkEmbeddingService chunkEmbeddingService;

    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            if (document.getId() == null) {
                document.setId(UUID.randomUUID());
            }
            return document;
        });

        documentService = new DocumentServiceImpl(
                documentRepository,
                documentChunkRepository,
                new TikaDocumentTypeDetector(),
                new LocalFileSystemDocumentStorage(storageDir.toString()),
                new TextExtractorImpl(new TikaTextExtractor(), new PdfBoxTextExtractor()),
                new ChunkingServiceImpl(new MarkdownSectionSplitter(), new TextSplitter()),
                chunkEmbeddingService
        );
    }

    @Test
    void uploadDocument_pdf_endsReadyWithPageCountAndStorageKey() throws IOException {
        Document result = uploadAndCaptureFinalState("sample.pdf", "application/pdf");

        assertThat(result.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(result.getPageCount()).isEqualTo(2);
        assertThat(result.getStorageKey()).isEqualTo(result.getId().toString());
        assertThat(storageDir.resolve(result.getStorageKey())).exists();
    }

    @Test
    void uploadDocument_docx_endsReadyWithNullPageCount() throws IOException {
        Document result = uploadAndCaptureFinalState("sample.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

        assertThat(result.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(result.getPageCount()).isNull();
        assertThat(result.getStorageKey()).isNotBlank();
    }

    @Test
    void uploadDocument_txt_endsReadyWithNullPageCount() throws IOException {
        Document result = uploadAndCaptureFinalState("sample.txt", "text/plain");

        assertThat(result.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(result.getPageCount()).isNull();
        assertThat(result.getStorageKey()).isNotBlank();
    }

    @Test
    void uploadDocument_markdown_endsReadyWithNullPageCount() throws IOException {
        Document result = uploadAndCaptureFinalState("sample.md", "text/markdown");

        assertThat(result.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(result.getPageCount()).isNull();
        assertThat(result.getStorageKey()).isNotBlank();
    }

    private Document uploadAndCaptureFinalState(String filename, String contentType) throws IOException {
        byte[] content = readFixture(filename);
        UploadDocumentCommand command = new UploadDocumentCommand(filename, contentType, content.length, content);

        UploadDocumentResponse response = documentService.uploadDocument(command);
        assertThat(response.status()).isEqualTo(DocumentStatus.READY);

        ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
        verify(documentRepository, times(2)).save(captor.capture());
        return captor.getValue();
    }

    private byte[] readFixture(String filename) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("documents/" + filename)) {
            return in.readAllBytes();
        }
    }
}
