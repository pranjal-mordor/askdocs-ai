package com.askdocs.ai.llm;

import com.askdocs.ai.prompt.Prompt;
import com.askdocs.exception.AnswerGenerationException;
import com.openai.client.OpenAIClient;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseOutputItem;
import com.openai.models.responses.ResponseOutputMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OpenAiLlmClient implements LlmClient {

    private final OpenAIClient openAIClient;
    private final String model;

    public OpenAiLlmClient(OpenAIClient openAIClient, @Value("${askdocs.llm.model}") String model) {
        this.openAIClient = openAIClient;
        this.model = model;
    }

    @Override
    public String generate(Prompt prompt) {
        ResponseCreateParams params = ResponseCreateParams.builder()
                .model(model)
                .instructions(prompt.instructions())
                .input(prompt.input())
                .build();

        Response response;
        try {
            response = openAIClient.responses().create(params);
        } catch (RuntimeException e) {
            throw new AnswerGenerationException("Failed to generate an answer via OpenAI.", e);
        }

        String text = extractOutputText(response);
        if (text.isBlank()) {
            throw new AnswerGenerationException("OpenAI returned no textual output.", null);
        }
        return text;
    }

    private String extractOutputText(Response response) {
        StringBuilder text = new StringBuilder();
        for (ResponseOutputItem item : response.output()) {
            if (item.isMessage()) {
                for (ResponseOutputMessage.Content content : item.asMessage().content()) {
                    if (content.isOutputText()) {
                        text.append(content.asOutputText().text());
                    }
                }
            }
        }
        return text.toString();
    }
}
