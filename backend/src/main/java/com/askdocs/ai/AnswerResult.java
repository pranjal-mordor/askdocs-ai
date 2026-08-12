package com.askdocs.ai;

import java.util.List;

public record AnswerResult(String answerText, List<Citation> citations) {
}
