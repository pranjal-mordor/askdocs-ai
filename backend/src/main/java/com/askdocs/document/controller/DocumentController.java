package com.askdocs.document.controller;

import com.askdocs.ai.AnswerResult;
import com.askdocs.ai.RagAnswerService;
import com.askdocs.document.dto.ChatRequest;
import com.askdocs.document.dto.ChatResponse;
import com.askdocs.document.dto.CitationResponse;
import com.askdocs.document.dto.DocumentResponse;
import com.askdocs.document.dto.UploadDocumentResponse;
import com.askdocs.document.service.DocumentService;
import com.askdocs.document.service.UploadDocumentCommand;
import com.askdocs.exception.InvalidRetrievalRequestException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final RagAnswerService ragAnswerService;

    public DocumentController(DocumentService documentService, RagAnswerService ragAnswerService) {
        this.documentService = documentService;
        this.ragAnswerService = ragAnswerService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadDocumentResponse> uploadDocument(@RequestParam("file") MultipartFile file) throws IOException {
        UploadDocumentCommand command = new UploadDocumentCommand(
                file.getOriginalFilename(),
                file.getContentType(),
                file.getSize(),
                file.getBytes()
        );

        UploadDocumentResponse response = documentService.uploadDocument(command);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<DocumentResponse>> listDocuments() {
        return ResponseEntity.ok(documentService.listDocuments());
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<DocumentResponse> getDocument(@PathVariable UUID documentId) {
        return ResponseEntity.ok(documentService.getDocument(documentId));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<Void> deleteDocument(@PathVariable UUID documentId) {
        documentService.deleteDocument(documentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{documentId}/chat")
    public ResponseEntity<ChatResponse> chat(@PathVariable UUID documentId, @RequestBody ChatRequest request) {
        if (request.question() == null || request.question().isBlank()) {
            throw new InvalidRetrievalRequestException("Question must not be blank.");
        }

        documentService.requireReady(documentId);

        AnswerResult result = ragAnswerService.answer(documentId, request.question());

        List<CitationResponse> citations = result.citations().stream()
                .map(citation -> new CitationResponse(citation.pageNumber(), citation.chunkIndex()))
                .toList();

        return ResponseEntity.ok(new ChatResponse(result.answerText(), citations));
    }
}
