package com.askdocs.ai;

import com.askdocs.ai.llm.LlmClient;
import com.askdocs.ai.prompt.Prompt;
import com.askdocs.ai.prompt.PromptBuilder;
import com.askdocs.ai.retrieval.RetrievalService;
import com.askdocs.ai.retrieval.RetrievedChunk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class RagAnswerServiceImpl implements RagAnswerService {

    private final RetrievalService retrievalService;
    private final PromptBuilder promptBuilder;
    private final LlmClient llmClient;
    private final int topK;

    public RagAnswerServiceImpl(RetrievalService retrievalService,
                                 PromptBuilder promptBuilder,
                                 LlmClient llmClient,
                                 @Value("${askdocs.retrieval.top-k}") int topK) {
        this.retrievalService = retrievalService;
        this.promptBuilder = promptBuilder;
        this.llmClient = llmClient;
        this.topK = topK;
    }

    @Override
    public AnswerResult answer(UUID documentId, String question) {
        List<RetrievedChunk> chunks = retrievalService.retrieve(documentId, question, topK);

        if (chunks.isEmpty()) {
            return new AnswerResult(PromptBuilder.NO_CONTEXT_ANSWER, List.of());
        }

        Prompt prompt = promptBuilder.build(question, chunks);
        String answerText = llmClient.generate(prompt);

        // The prompt instructs the model to reply with this exact sentence when the retrieved
        // chunks don't actually contain enough information to answer - retrieval always returns
        // its nearest neighbors regardless of relevance, so citing them here would be misleading.
        if (answerText.strip().equals(PromptBuilder.NO_CONTEXT_ANSWER)) {
            return new AnswerResult(answerText, List.of());
        }

        List<Citation> citations = chunks.stream()
                .map(chunk -> new Citation(chunk.pageNumber(), chunk.chunkIndex()))
                .toList();

        return new AnswerResult(answerText, citations);
    }
}
