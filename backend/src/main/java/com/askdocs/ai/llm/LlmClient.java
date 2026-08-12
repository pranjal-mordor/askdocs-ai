package com.askdocs.ai.llm;

import com.askdocs.ai.prompt.Prompt;

public interface LlmClient {

    String generate(Prompt prompt);
}
