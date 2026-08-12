package com.askdocs.ai.prompt;

import com.askdocs.ai.retrieval.RetrievedChunk;

import java.util.List;

public interface PromptBuilder {

    /**
     * The exact phrase the model is instructed to use when the supplied context is insufficient.
     * Reused verbatim by the deterministic empty-retrieval result so both paths read consistently.
     */
    String NO_CONTEXT_ANSWER = "The answer cannot be determined from the provided document.";

    Prompt build(String question, List<RetrievedChunk> chunks);
}
