package com.askdocs.document.chunking;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class MarkdownSectionSplitter {

    private static final Pattern HEADING = Pattern.compile("(?m)^#{1,6}\\s+.+$");

    public List<String> split(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        List<Integer> headingStarts = new ArrayList<>();
        Matcher matcher = HEADING.matcher(text);
        while (matcher.find()) {
            headingStarts.add(matcher.start());
        }

        if (headingStarts.isEmpty()) {
            return List.of(text);
        }

        List<String> sections = new ArrayList<>();
        if (headingStarts.get(0) > 0) {
            String preamble = text.substring(0, headingStarts.get(0));
            if (!preamble.isBlank()) {
                sections.add(preamble);
            }
        }

        for (int i = 0; i < headingStarts.size(); i++) {
            int sectionStart = headingStarts.get(i);
            int sectionEnd = (i + 1 < headingStarts.size()) ? headingStarts.get(i + 1) : text.length();
            sections.add(text.substring(sectionStart, sectionEnd));
        }

        return sections;
    }
}
