package com.askdocs.document.chunking;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownSectionSplitterTest {

    private final MarkdownSectionSplitter splitter = new MarkdownSectionSplitter();

    @Test
    void split_blankInput_returnsNoSections() {
        assertThat(splitter.split(null)).isEmpty();
        assertThat(splitter.split("   ")).isEmpty();
    }

    @Test
    void split_noHeadings_returnsWholeTextAsSingleSection() {
        String text = "Plain text with no heading syntax at all.";

        List<String> sections = splitter.split(text);

        assertThat(sections).containsExactly(text);
    }

    @Test
    void split_headingAtStart_returnsOneSectionPerHeading() {
        String text = "# Heading One\ncontent one\n## Heading Two\ncontent two";

        List<String> sections = splitter.split(text);

        assertThat(sections).hasSize(2);
        assertThat(sections.get(0)).startsWith("# Heading One").contains("content one");
        assertThat(sections.get(1)).startsWith("## Heading Two").contains("content two");
    }

    @Test
    void split_textBeforeFirstHeading_isKeptAsPreambleSection() {
        String text = "intro text before any heading\n# Heading One\ncontent one";

        List<String> sections = splitter.split(text);

        assertThat(sections).hasSize(2);
        assertThat(sections.get(0)).isEqualTo("intro text before any heading\n");
        assertThat(sections.get(1)).startsWith("# Heading One").contains("content one");
    }

    @Test
    void split_hashInMiddleOfLine_isNotTreatedAsHeading() {
        String text = "see issue #123 for details, no real heading here";

        List<String> sections = splitter.split(text);

        assertThat(sections).containsExactly(text);
    }
}
