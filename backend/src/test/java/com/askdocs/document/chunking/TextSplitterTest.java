package com.askdocs.document.chunking;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TextSplitterTest {

    private final TextSplitter splitter = new TextSplitter();

    @Test
    void split_blankInput_returnsNoChunks() {
        assertThat(splitter.split(null)).isEmpty();
        assertThat(splitter.split("")).isEmpty();
        assertThat(splitter.split("   \n\t  ")).isEmpty();
    }

    @Test
    void split_smallInput_returnsSingleChunk() {
        String text = "A short piece of text.";

        List<String> chunks = splitter.split(text);

        assertThat(chunks).containsExactly(text);
    }

    @Test
    void split_targetSizedInput_returnsSingleChunk() {
        String text = filler('a', 1000);

        List<String> chunks = splitter.split(text);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).hasSize(1000);
    }

    @Test
    void split_largeInput_neverExceedsMaximumChunkSize() {
        String text = filler('a', 5000);

        List<String> chunks = splitter.split(text);

        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.length()).isLessThanOrEqualTo(1200));
    }

    @Test
    void split_noNaturalBoundary_overlapIsExactlyHundredCharacters() {
        String text = filler('a', 2200);

        List<String> chunks = splitter.split(text);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0)).hasSize(1200);
        assertThat(chunks.get(1)).hasSize(1100);
        assertThat(chunks.get(0).substring(1100, 1200)).isEqualTo(chunks.get(1).substring(0, 100));
        assertThat(chunks.get(0)).isEqualTo(text.substring(0, 1200));
        assertThat(chunks.get(1)).isEqualTo(text.substring(1100, 2200));
    }

    @Test
    void split_prefersParagraphBoundaryOverHardCut() {
        String text = filler('a', 1000) + "\n\n" + filler('b', 200);

        List<String> chunks = splitter.split(text);

        assertThat(chunks.get(0)).hasSize(1000);
        assertThat(chunks.get(0)).doesNotContain("b");
    }

    @Test
    void split_prefersSentenceBoundaryWhenNoParagraphBoundary() {
        String text = filler('a', 1000) + ". " + filler('b', 200);

        List<String> chunks = splitter.split(text);

        assertThat(chunks.get(0)).hasSize(1001);
        assertThat(chunks.get(0)).endsWith(".");
        assertThat(chunks.get(0)).doesNotContain("b");
    }

    @Test
    void split_hardCutFallback_whenNoBoundaryFoundInWindow() {
        String text = filler('a', 1400);

        List<String> chunks = splitter.split(text);

        assertThat(chunks.get(0)).hasSize(1200);
    }

    @Test
    void split_neverProducesEmptyOrBlankChunks() {
        String text = filler('a', 1050) + " ".repeat(300);

        List<String> chunks = splitter.split(text);

        assertThat(chunks).noneMatch(String::isBlank);
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).isEqualTo(filler('a', 1050));
    }

    @Test
    void split_overlapPrefersNearbyWordBoundary_avoidsMidWordCut() {
        String textA = filler('a', 1105);
        String textB = filler('b', 894);
        String text = textA + " " + textB;

        List<String> chunks = splitter.split(text);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0)).hasSize(1200).endsWith("b".repeat(94));
        assertThat(chunks.get(1)).isEqualTo(textB);
        assertThat(chunks.get(1)).doesNotStartWith("a");
    }

    @Test
    void split_overlapFallsBackToExactOffset_whenNoWordBoundaryWithinSearchRadius() {
        String textA = filler('a', 1130);
        String textB = filler('b', 700);
        String text = textA + " " + textB;

        List<String> chunks = splitter.split(text);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(1).substring(0, 30)).isEqualTo(filler('a', 30));
    }

    @Test
    void split_mergesSmallTrailingFragmentIntoPrecedingChunk() {
        String textA = filler('a', 1150);
        String textB = filler('b', 5);
        String text = textA + "\n\n" + textB;

        List<String> chunks = splitter.split(text);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).contains(textA).contains(textB);
    }

    private static String filler(char c, int length) {
        return String.valueOf(c).repeat(length);
    }
}
