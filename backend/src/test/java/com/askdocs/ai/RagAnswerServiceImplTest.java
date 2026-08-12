package com.askdocs.ai;

import com.askdocs.ai.llm.LlmClient;
import com.askdocs.ai.prompt.Prompt;
import com.askdocs.ai.prompt.PromptBuilder;
import com.askdocs.ai.prompt.PromptBuilderImpl;
import com.askdocs.ai.retrieval.RetrievalService;
import com.askdocs.ai.retrieval.RetrievedChunk;
import com.askdocs.exception.AnswerGenerationException;
import com.askdocs.exception.InvalidRetrievalRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Uses the real PromptBuilderImpl (a deterministic pure component) rather than mocking it, per the
 * project's testing guidance to mock only genuine boundaries. RetrievalService and LlmClient are
 * the genuine boundaries (persistence/pgvector and the OpenAI network call respectively) and are
 * mocked here.
 */
@ExtendWith(MockitoExtension.class)
class RagAnswerServiceImplTest {

    private static final int TOP_K = 5;

    @Mock
    private RetrievalService retrievalService;

    @Mock
    private LlmClient llmClient;

    private final PromptBuilder promptBuilder = new PromptBuilderImpl();

    private RagAnswerService ragAnswerService;

    @BeforeEach
    void setUp() {
        ragAnswerService = new RagAnswerServiceImpl(retrievalService, promptBuilder, llmClient, TOP_K);
    }

    @Test
    void answer_normalFlow_retrievesBuildsPromptAndGeneratesAnswerWithCitations() {
        UUID documentId = UUID.randomUUID();
        RetrievedChunk chunk = new RetrievedChunk(UUID.randomUUID(), documentId, 3, 7, "Refunds within 30 days.");
        when(retrievalService.retrieve(documentId, "What is the refund policy?", TOP_K)).thenReturn(List.of(chunk));
        when(llmClient.generate(any(Prompt.class))).thenReturn("Refunds are available within 30 days. [Source 1]");

        AnswerResult result = ragAnswerService.answer(documentId, "What is the refund policy?");

        assertThat(result.answerText()).isEqualTo("Refunds are available within 30 days. [Source 1]");
        assertThat(result.citations()).containsExactly(new Citation(3, 7));
    }

    @Test
    void answer_retrievalOrderIsPreservedIntoPromptAndCitations() {
        UUID documentId = UUID.randomUUID();
        RetrievedChunk first = new RetrievedChunk(UUID.randomUUID(), documentId, 1, 0, "ALPHA_TEXT");
        RetrievedChunk second = new RetrievedChunk(UUID.randomUUID(), documentId, 2, 1, "BRAVO_TEXT");
        when(retrievalService.retrieve(documentId, "question", TOP_K)).thenReturn(List.of(first, second));
        when(llmClient.generate(any(Prompt.class))).thenReturn("answer");

        AnswerResult result = ragAnswerService.answer(documentId, "question");

        assertThat(result.citations()).containsExactly(new Citation(1, 0), new Citation(2, 1));

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(llmClient).generate(promptCaptor.capture());
        String promptInput = promptCaptor.getValue().input();
        assertThat(promptInput.indexOf("ALPHA_TEXT")).isLessThan(promptInput.indexOf("BRAVO_TEXT"));
        assertThat(promptInput).contains("[Source 1]").contains("[Source 2]");
    }

    @Test
    void answer_emptyRetrieval_returnsDeterministicResultWithoutCallingLlmClient() {
        UUID documentId = UUID.randomUUID();
        when(retrievalService.retrieve(documentId, "question", TOP_K)).thenReturn(List.of());

        AnswerResult result = ragAnswerService.answer(documentId, "question");

        assertThat(result.answerText()).isEqualTo(PromptBuilder.NO_CONTEXT_ANSWER);
        assertThat(result.citations()).isEmpty();
        verifyNoInteractions(llmClient);
    }

    @Test
    void answer_llmIndicatesInsufficientContextDespiteNonEmptyChunks_returnsEmptyCitations() {
        UUID documentId = UUID.randomUUID();
        RetrievedChunk chunk = new RetrievedChunk(UUID.randomUUID(), documentId, 1, 0, "Unrelated text.");
        when(retrievalService.retrieve(documentId, "What is the capital of Japan?", TOP_K)).thenReturn(List.of(chunk));
        when(llmClient.generate(any(Prompt.class))).thenReturn(PromptBuilder.NO_CONTEXT_ANSWER);

        AnswerResult result = ragAnswerService.answer(documentId, "What is the capital of Japan?");

        assertThat(result.answerText()).isEqualTo(PromptBuilder.NO_CONTEXT_ANSWER);
        assertThat(result.citations()).isEmpty();
    }

    @Test
    void answer_llmAnswerHasSurroundingWhitespace_stillTreatedAsNoContextAnswer() {
        UUID documentId = UUID.randomUUID();
        RetrievedChunk chunk = new RetrievedChunk(UUID.randomUUID(), documentId, 1, 0, "Unrelated text.");
        when(retrievalService.retrieve(documentId, "question", TOP_K)).thenReturn(List.of(chunk));
        when(llmClient.generate(any(Prompt.class))).thenReturn("  " + PromptBuilder.NO_CONTEXT_ANSWER + "\n");

        AnswerResult result = ragAnswerService.answer(documentId, "question");

        assertThat(result.citations()).isEmpty();
    }

    @Test
    void answer_retrievalFailure_doesNotCallLlmClientAndPropagates() {
        UUID documentId = UUID.randomUUID();
        when(retrievalService.retrieve(eq(documentId), any(String.class), anyInt()))
                .thenThrow(new InvalidRetrievalRequestException("topK must be positive, but was 0."));

        assertThatThrownBy(() -> ragAnswerService.answer(documentId, "question"))
                .isInstanceOf(InvalidRetrievalRequestException.class);

        verifyNoInteractions(llmClient);
    }

    @Test
    void answer_llmClientFailure_propagates() {
        UUID documentId = UUID.randomUUID();
        RetrievedChunk chunk = new RetrievedChunk(UUID.randomUUID(), documentId, 1, 0, "text");
        when(retrievalService.retrieve(documentId, "question", TOP_K)).thenReturn(List.of(chunk));
        when(llmClient.generate(any(Prompt.class)))
                .thenThrow(new AnswerGenerationException("Failed to generate an answer via OpenAI.", new RuntimeException("boom")));

        assertThatThrownBy(() -> ragAnswerService.answer(documentId, "question"))
                .isInstanceOf(AnswerGenerationException.class);
    }

    @Test
    void answer_neverAccessesRepositoriesDirectly_onlyRetrievalServiceAndLlmClientAreDependencies() {
        // Compile-time guarantee: RagAnswerServiceImpl's constructor only accepts RetrievalService,
        // PromptBuilder, LlmClient, and a topK int - no repository type is an available dependency.
        assertThat(RagAnswerServiceImpl.class.getDeclaredConstructors()).hasSize(1);
        Class<?>[] parameterTypes = RagAnswerServiceImpl.class.getDeclaredConstructors()[0].getParameterTypes();
        assertThat(parameterTypes).containsExactly(RetrievalService.class, PromptBuilder.class, LlmClient.class, int.class);
    }
}
