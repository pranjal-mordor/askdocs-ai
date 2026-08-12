package com.askdocs.ai.prompt;

import com.askdocs.ai.retrieval.RetrievedChunk;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PromptBuilderImplTest {

    private final PromptBuilder promptBuilder = new PromptBuilderImpl();

    @Test
    void build_includesQuestionVerbatim() {
        Prompt prompt = promptBuilder.build("What is the refund policy?", List.of(chunk(5, 2, "Refunds within 30 days.")));

        assertThat(prompt.input()).contains("What is the refund policy?");
    }

    @Test
    void build_includesChunksInDeterministicOrderWithStableSourceLabels() {
        RetrievedChunk first = chunk(0, 1, "first chunk text");
        RetrievedChunk second = chunk(3, 2, "second chunk text");
        RetrievedChunk third = chunk(7, 3, "third chunk text");

        Prompt prompt = promptBuilder.build("question", List.of(first, second, third));

        int indexSource1 = prompt.input().indexOf("[Source 1]");
        int indexSource2 = prompt.input().indexOf("[Source 2]");
        int indexSource3 = prompt.input().indexOf("[Source 3]");
        assertThat(indexSource1).isGreaterThanOrEqualTo(0);
        assertThat(indexSource2).isGreaterThan(indexSource1);
        assertThat(indexSource3).isGreaterThan(indexSource2);
    }

    @Test
    void build_preservesPageAndChunkMetadataPerSource() {
        Prompt prompt = promptBuilder.build("question", List.of(chunk(4, 9, "text")));

        assertThat(prompt.input()).contains("[Source 1]\nPage: 4\nChunk: 9\nText:\ntext");
    }

    @Test
    void build_instructionsEnforceDocumentOnlyAnswering() {
        Prompt prompt = promptBuilder.build("question", List.of(chunk(1, 1, "text")));

        assertThat(prompt.instructions())
                .contains("ONLY the document context")
                .contains("Do not use outside knowledge")
                .contains("Do not invent or assume facts")
                .contains(PromptBuilder.NO_CONTEXT_ANSWER)
                .contains("[Source N]");
    }

    @Test
    void build_emptyChunkList_producesQuestionWithNoSourcesAndDoesNotThrow() {
        Prompt prompt = promptBuilder.build("question", List.of());

        assertThat(prompt.input()).contains("Question:\nquestion").contains("Context:\n");
        assertThat(prompt.input()).doesNotContain("[Source");
    }

    @Test
    void build_nullPageNumber_isNotFabricated() {
        RetrievedChunk chunkWithoutPage = new RetrievedChunk(UUID.randomUUID(), UUID.randomUUID(), null, 2, "txt chunk text");

        Prompt prompt = promptBuilder.build("question", List.of(chunkWithoutPage));

        assertThat(prompt.input()).contains("Page: N/A");
        assertThat(prompt.input()).doesNotContain("Page: 0");
    }

    @Test
    void build_doesNotOmitOrReorderAnyChunkText() {
        RetrievedChunk first = chunk(0, 1, "ALPHA_MARKER");
        RetrievedChunk second = chunk(1, 2, "BRAVO_MARKER");
        RetrievedChunk third = chunk(2, 3, "CHARLIE_MARKER");

        Prompt prompt = promptBuilder.build("question", List.of(first, second, third));

        assertThat(prompt.input())
                .contains("ALPHA_MARKER")
                .contains("BRAVO_MARKER")
                .contains("CHARLIE_MARKER");
        int alpha = prompt.input().indexOf("ALPHA_MARKER");
        int bravo = prompt.input().indexOf("BRAVO_MARKER");
        int charlie = prompt.input().indexOf("CHARLIE_MARKER");
        assertThat(alpha).isLessThan(bravo);
        assertThat(bravo).isLessThan(charlie);
    }

    private static RetrievedChunk chunk(Integer pageNumber, Integer chunkIndex, String text) {
        return new RetrievedChunk(UUID.randomUUID(), UUID.randomUUID(), pageNumber, chunkIndex, text);
    }
}
