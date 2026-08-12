package com.askdocs.document.controller;

import com.askdocs.ai.AnswerResult;
import com.askdocs.ai.Citation;
import com.askdocs.ai.RagAnswerService;
import com.askdocs.document.dto.DocumentResponse;
import com.askdocs.document.dto.UploadDocumentResponse;
import com.askdocs.document.entity.DocumentStatus;
import com.askdocs.document.service.DocumentService;
import com.askdocs.document.service.UploadDocumentCommand;
import com.askdocs.exception.AnswerGenerationException;
import com.askdocs.exception.DocumentNotFoundException;
import com.askdocs.exception.DocumentNotReadyException;
import com.askdocs.exception.GlobalExceptionHandler;
import com.askdocs.exception.UnsupportedDocumentTypeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DocumentControllerTest {

    @Mock
    private DocumentService documentService;

    @Mock
    private RagAnswerService ragAnswerService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        DocumentController controller = new DocumentController(documentService, ragAnswerService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void uploadDocument_txt_returnsCreatedResponse() throws Exception {
        UUID documentId = UUID.randomUUID();
        when(documentService.uploadDocument(any(UploadDocumentCommand.class)))
                .thenReturn(new UploadDocumentResponse(documentId, DocumentStatus.READY));

        MockMultipartFile file = new MockMultipartFile("file", "report.txt", "text/plain", "content".getBytes());

        mockMvc.perform(multipart("/api/documents").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentId").value(documentId.toString()))
                .andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    void uploadDocument_missingFilePart_returnsBadRequest() throws Exception {
        mockMvc.perform(multipart("/api/documents"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadDocument_emptyFile_returnsBadRequest() throws Exception {
        when(documentService.uploadDocument(any(UploadDocumentCommand.class)))
                .thenThrow(new com.askdocs.exception.InvalidDocumentUploadException("Uploaded file must not be empty."));

        MockMultipartFile emptyFile = new MockMultipartFile("file", "report.txt", "text/plain", new byte[0]);

        mockMvc.perform(multipart("/api/documents").file(emptyFile))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadDocument_unsupportedType_returnsUnsupportedMediaType() throws Exception {
        when(documentService.uploadDocument(any(UploadDocumentCommand.class)))
                .thenThrow(new UnsupportedDocumentTypeException("Unsupported document type: image/png"));

        MockMultipartFile file = new MockMultipartFile("file", "photo.png", "image/png", "fake-image-bytes".getBytes());

        mockMvc.perform(multipart("/api/documents").file(file))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void uploadDocument_exceedsMaxUploadSize_returnsPayloadTooLarge() throws Exception {
        when(documentService.uploadDocument(any(UploadDocumentCommand.class)))
                .thenThrow(new MaxUploadSizeExceededException(25L * 1024 * 1024));

        MockMultipartFile file = new MockMultipartFile("file", "large.pdf", "application/pdf", "content".getBytes());

        mockMvc.perform(multipart("/api/documents").file(file))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void listDocuments_returnsDocuments() throws Exception {
        UUID documentId = UUID.randomUUID();
        Instant now = Instant.now();
        DocumentResponse document = new DocumentResponse(documentId, "report.pdf", "application/pdf", 2048L, 4,
                DocumentStatus.READY, now, now);
        when(documentService.listDocuments()).thenReturn(List.of(document));

        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(documentId.toString()))
                .andExpect(jsonPath("$[0].originalFilename").value("report.pdf"))
                .andExpect(jsonPath("$[0].contentType").value("application/pdf"))
                .andExpect(jsonPath("$[0].fileSize").value(2048))
                .andExpect(jsonPath("$[0].pageCount").value(4))
                .andExpect(jsonPath("$[0].status").value("READY"));
    }

    @Test
    void listDocuments_noDocuments_returnsEmptyArray() throws Exception {
        when(documentService.listDocuments()).thenReturn(List.of());

        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getDocument_existingDocument_returnsMetadata() throws Exception {
        UUID documentId = UUID.randomUUID();
        Instant now = Instant.now();
        DocumentResponse document = new DocumentResponse(documentId, "report.pdf", "application/pdf", 2048L, 4,
                DocumentStatus.READY, now, now);
        when(documentService.getDocument(documentId)).thenReturn(document);

        mockMvc.perform(get("/api/documents/{documentId}", documentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(documentId.toString()))
                .andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    void getDocument_missingDocument_returnsNotFound() throws Exception {
        UUID documentId = UUID.randomUUID();
        when(documentService.getDocument(documentId))
                .thenThrow(new DocumentNotFoundException("Document not found: " + documentId));

        mockMvc.perform(get("/api/documents/{documentId}", documentId))
                .andExpect(status().isNotFound());
    }

    @Test
    void getDocument_malformedDocumentId_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/documents/{documentId}", "not-a-uuid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(documentService);
    }

    @Test
    void deleteDocument_existingDocument_returnsNoContent() throws Exception {
        UUID documentId = UUID.randomUUID();

        mockMvc.perform(delete("/api/documents/{documentId}", documentId))
                .andExpect(status().isNoContent());

        verify(documentService).deleteDocument(documentId);
    }

    @Test
    void deleteDocument_missingDocument_returnsNotFound() throws Exception {
        UUID documentId = UUID.randomUUID();
        doThrow(new DocumentNotFoundException("Document not found: " + documentId))
                .when(documentService).deleteDocument(documentId);

        mockMvc.perform(delete("/api/documents/{documentId}", documentId))
                .andExpect(status().isNotFound());
    }

    @Test
    void chat_validQuestion_returnsAnswerWithCitations() throws Exception {
        UUID documentId = UUID.randomUUID();
        AnswerResult result = new AnswerResult("Refunds are available within 30 days.",
                List.of(new Citation(2, 5)));
        when(ragAnswerService.answer(documentId, "What is the refund policy?")).thenReturn(result);

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{\"question\":\"What is the refund policy?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Refunds are available within 30 days."))
                .andExpect(jsonPath("$.citations[0].page").value(2))
                .andExpect(jsonPath("$.citations[0].chunk").value(5));

        verify(documentService).requireReady(documentId);
    }

    @Test
    void chat_missingQuestionField_returnsBadRequestWithoutCallingRagAnswerService() throws Exception {
        UUID documentId = UUID.randomUUID();

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ragAnswerService);
    }

    @Test
    void chat_blankQuestion_returnsBadRequestWithoutCallingRagAnswerService() throws Exception {
        UUID documentId = UUID.randomUUID();

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{\"question\":\"   \"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ragAnswerService);
    }

    @Test
    void chat_malformedRequestBody_returnsBadRequest() throws Exception {
        UUID documentId = UUID.randomUUID();

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("not-json"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ragAnswerService);
    }

    @Test
    void chat_invalidDocumentId_returnsBadRequestWithoutCallingServices() throws Exception {
        mockMvc.perform(post("/api/documents/{documentId}/chat", "not-a-uuid")
                        .contentType("application/json")
                        .content("{\"question\":\"question\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(documentService);
        verifyNoInteractions(ragAnswerService);
    }

    @Test
    void chat_documentNotFound_returnsNotFoundWithoutCallingRagAnswerService() throws Exception {
        UUID documentId = UUID.randomUUID();
        doThrow(new DocumentNotFoundException("Document not found: " + documentId))
                .when(documentService).requireReady(documentId);

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{\"question\":\"question\"}"))
                .andExpect(status().isNotFound());

        verifyNoInteractions(ragAnswerService);
    }

    @Test
    void chat_documentNotReady_returnsConflictWithoutCallingRagAnswerService() throws Exception {
        UUID documentId = UUID.randomUUID();
        doThrow(new DocumentNotReadyException("Document is not ready for questions (status: PROCESSING)."))
                .when(documentService).requireReady(documentId);

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{\"question\":\"question\"}"))
                .andExpect(status().isConflict());

        verifyNoInteractions(ragAnswerService);
    }

    @Test
    void chat_ragAnswerServiceFailure_returnsInternalServerErrorWithoutStackTrace() throws Exception {
        UUID documentId = UUID.randomUUID();
        when(ragAnswerService.answer(documentId, "question"))
                .thenThrow(new AnswerGenerationException("Failed to generate an answer via OpenAI.", new RuntimeException("boom")));

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{\"question\":\"question\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.message", not(containsString("boom"))));
    }

    @Test
    void chat_emptyRetrieval_returnsDeterministicAnswerWithNoCitations() throws Exception {
        UUID documentId = UUID.randomUUID();
        when(ragAnswerService.answer(documentId, "question"))
                .thenReturn(new AnswerResult("The answer cannot be determined from the provided document.", List.of()));

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{\"question\":\"question\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("The answer cannot be determined from the provided document."))
                .andExpect(jsonPath("$.citations").isEmpty());
    }

    @Test
    void chat_citationMapping_exposesOnlyPageAndChunkFields() throws Exception {
        UUID documentId = UUID.randomUUID();
        when(ragAnswerService.answer(documentId, "question"))
                .thenReturn(new AnswerResult("answer", List.of(new Citation(4, 9))));

        mockMvc.perform(post("/api/documents/{documentId}/chat", documentId)
                        .contentType("application/json")
                        .content("{\"question\":\"question\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.citations[0].page").value(4))
                .andExpect(jsonPath("$.citations[0].chunk").value(9))
                .andExpect(jsonPath("$.citations[0].pageNumber").doesNotExist())
                .andExpect(jsonPath("$.citations[0].chunkIndex").doesNotExist())
                .andExpect(jsonPath("$.citations[0].chunkId").doesNotExist())
                .andExpect(jsonPath("$.citations[0].documentId").doesNotExist())
                .andExpect(jsonPath("$.citations[0].text").doesNotExist());
    }
}
