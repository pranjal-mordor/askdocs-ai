package com.askdocs.ai.prompt;

import com.askdocs.ai.retrieval.RetrievedChunk;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PromptBuilderImpl implements PromptBuilder {

    private static final String INSTRUCTIONS = """
            You answer questions using ONLY the document context supplied below. Follow these rules strictly:
            1. Answer using only the supplied document context. Do not use outside knowledge.
            2. Do not invent or assume facts that are not present in the supplied context.
            3. If the supplied context does not contain enough information to answer the question, respond exactly: "%s"
            4. Clearly distinguish between facts stated in the document and any uncertainty in your answer.
            5. When you state a fact from the document, cite its source using the exact [Source N] label shown below. Do not invent source labels or citations that are not listed below.""".formatted(NO_CONTEXT_ANSWER);

    @Override
    public Prompt build(String question, List<RetrievedChunk> chunks) {
        StringBuilder input = new StringBuilder();
        input.append("Question:\n").append(question).append("\n\nContext:\n");

        for (int i = 0; i < chunks.size(); i++) {
            if (i > 0) {
                input.append("\n");
            }
            appendSource(input, i + 1, chunks.get(i));
        }

        return new Prompt(INSTRUCTIONS, input.toString());
    }

    private void appendSource(StringBuilder input, int sourceNumber, RetrievedChunk chunk) {
        String page = chunk.pageNumber() == null ? "N/A" : chunk.pageNumber().toString();
        input.append("[Source ").append(sourceNumber).append("]\n")
                .append("Page: ").append(page).append("\n")
                .append("Chunk: ").append(chunk.chunkIndex()).append("\n")
                .append("Text:\n").append(chunk.text()).append("\n");
    }
}
