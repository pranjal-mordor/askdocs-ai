package com.askdocs.document.dto;

import java.util.List;

public record ChatResponse(String answer, List<CitationResponse> citations) {
}
