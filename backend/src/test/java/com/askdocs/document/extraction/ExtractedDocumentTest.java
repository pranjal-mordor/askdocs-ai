package com.askdocs.document.extraction;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExtractedDocumentTest {

    @Test
    void of_defaultsMarkdownToFalse() {
        ExtractedDocument extracted = ExtractedDocument.of("some text");

        assertThat(extracted.markdown()).isFalse();
        assertThat(extracted.pageCount()).isNull();
        assertThat(extracted.pages()).isNull();
    }

    @Test
    void ofPages_defaultsMarkdownToFalse() {
        ExtractedDocument extracted = ExtractedDocument.ofPages(List.of("page one", "page two"));

        assertThat(extracted.markdown()).isFalse();
        assertThat(extracted.pageCount()).isEqualTo(2);
    }

    @Test
    void threeArgConstructor_defaultsMarkdownToFalse() {
        ExtractedDocument extracted = new ExtractedDocument("text", 3, null);

        assertThat(extracted.markdown()).isFalse();
    }

    @Test
    void asMarkdown_flipsOnlyTheMarkdownFlag() {
        ExtractedDocument extracted = ExtractedDocument.of("some text").asMarkdown();

        assertThat(extracted.markdown()).isTrue();
        assertThat(extracted.text()).isEqualTo("some text");
        assertThat(extracted.pageCount()).isNull();
        assertThat(extracted.pages()).isNull();
    }
}
