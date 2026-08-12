package com.askdocs.document.extraction;

import java.util.List;

public record ExtractedDocument(String text, Integer pageCount, List<String> pages, boolean markdown) {

    public ExtractedDocument(String text, Integer pageCount, List<String> pages) {
        this(text, pageCount, pages, false);
    }

    public static ExtractedDocument of(String text) {
        return new ExtractedDocument(text, null, null, false);
    }

    public static ExtractedDocument ofPages(List<String> pages) {
        String combinedText = String.join("\n", pages);
        return new ExtractedDocument(combinedText, pages.size(), List.copyOf(pages), false);
    }

    public ExtractedDocument asMarkdown() {
        return new ExtractedDocument(text, pageCount, pages, true);
    }
}
