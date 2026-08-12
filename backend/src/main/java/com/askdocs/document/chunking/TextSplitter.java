package com.askdocs.document.chunking;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TextSplitter {

    static final int TARGET_CHUNK_SIZE = 1000;
    static final int MAX_CHUNK_SIZE = 1200;
    static final int OVERLAP = 100;
    static final int WORD_BOUNDARY_SEARCH_RADIUS = 20;

    private static final Pattern PARAGRAPH_BOUNDARY = Pattern.compile("\n\\s*\n");
    private static final Pattern SENTENCE_BOUNDARY = Pattern.compile("[.!?][\"')\\]]?\\s+");

    public List<String> split(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        List<int[]> ranges = computeRanges(text);
        mergeTrailingFragmentIfSmallEnough(ranges, text.length());

        List<String> chunks = new ArrayList<>();
        for (int[] range : ranges) {
            String chunkText = text.substring(range[0], range[1]).strip();
            if (!chunkText.isBlank()) {
                chunks.add(chunkText);
            }
        }
        return chunks;
    }

    private List<int[]> computeRanges(String text) {
        List<int[]> ranges = new ArrayList<>();
        int length = text.length();
        int start = 0;

        while (start < length) {
            int end = (start + TARGET_CHUNK_SIZE >= length) ? length : findBoundary(text, start, length);
            ranges.add(new int[] {start, end});
            if (end >= length) {
                break;
            }
            start = nextStart(text, end);
        }
        return ranges;
    }

    /**
     * Overlap intent is exactly OVERLAP characters back from {@code end}. If a word boundary
     * (whitespace) exists within WORD_BOUNDARY_SEARCH_RADIUS of that raw position, the start is
     * nudged onto it so the next chunk doesn't begin mid-word. Otherwise, falls back to the raw
     * offset unchanged.
     */
    private int nextStart(String text, int end) {
        int rawStart = end - OVERLAP;
        for (int offset = 0; offset <= WORD_BOUNDARY_SEARCH_RADIUS; offset++) {
            int forward = rawStart + offset;
            if (forward < end && isWordBoundary(text, forward)) {
                return forward;
            }
            int backward = rawStart - offset;
            if (backward > 0 && isWordBoundary(text, backward)) {
                return backward;
            }
        }
        return rawStart;
    }

    private boolean isWordBoundary(String text, int position) {
        return Character.isWhitespace(text.charAt(position - 1));
    }

    private int findBoundary(String text, int start, int length) {
        int searchFrom = start + TARGET_CHUNK_SIZE;
        int searchTo = Math.min(start + MAX_CHUNK_SIZE, length);

        int paragraphEnd = findPatternEnd(PARAGRAPH_BOUNDARY, text, searchFrom, searchTo);
        if (paragraphEnd != -1) {
            return paragraphEnd;
        }

        int sentenceEnd = findPatternEnd(SENTENCE_BOUNDARY, text, searchFrom, searchTo);
        if (sentenceEnd != -1) {
            return sentenceEnd;
        }

        return searchTo;
    }

    private int findPatternEnd(Pattern pattern, String text, int from, int to) {
        if (from >= to) {
            return -1;
        }
        Matcher matcher = pattern.matcher(text.substring(from, to));
        if (matcher.find()) {
            return from + matcher.end();
        }
        return -1;
    }

    private void mergeTrailingFragmentIfSmallEnough(List<int[]> ranges, int textLength) {
        if (ranges.size() < 2) {
            return;
        }
        int[] secondLast = ranges.get(ranges.size() - 2);
        int mergedLength = textLength - secondLast[0];
        if (mergedLength <= MAX_CHUNK_SIZE) {
            ranges.remove(ranges.size() - 1);
            ranges.set(ranges.size() - 1, new int[] {secondLast[0], textLength});
        }
    }
}
