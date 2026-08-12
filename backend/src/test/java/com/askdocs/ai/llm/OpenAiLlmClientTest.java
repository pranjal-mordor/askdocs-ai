package com.askdocs.ai.llm;

import com.askdocs.ai.prompt.Prompt;
import com.askdocs.exception.AnswerGenerationException;
import com.openai.client.OpenAIClient;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseOutputItem;
import com.openai.models.responses.ResponseOutputMessage;
import com.openai.models.responses.ResponseOutputText;
import com.openai.services.blocking.ResponseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Mocks the OpenAI SDK boundary (OpenAIClient/ResponseService and the Response object graph) so
 * this suite never makes a real network call. Response/ResponseOutputItem/ResponseOutputMessage
 * are mocked rather than built via their real builders, since Response has many SDK-mandated
 * fields unrelated to this test's concern (id, error, incompleteDetails, toolChoice, tools, ...).
 */
@ExtendWith(MockitoExtension.class)
class OpenAiLlmClientTest {

    @Mock
    private OpenAIClient openAIClient;

    @Mock
    private ResponseService responseService;

    @Mock
    private Response response;

    @Mock
    private ResponseOutputItem outputItem;

    @Mock
    private ResponseOutputMessage outputMessage;

    @Mock
    private ResponseOutputMessage.Content content;

    @Mock
    private ResponseOutputText outputText;

    private OpenAiLlmClient llmClient;

    @BeforeEach
    void setUp() {
        lenient().when(openAIClient.responses()).thenReturn(responseService);
        llmClient = new OpenAiLlmClient(openAIClient, "gpt-4o-mini");
    }

    @Test
    void generate_success_returnsConcatenatedOutputText() {
        when(responseService.create(any(ResponseCreateParams.class))).thenReturn(response);
        when(response.output()).thenReturn(List.of(outputItem));
        when(outputItem.isMessage()).thenReturn(true);
        when(outputItem.asMessage()).thenReturn(outputMessage);
        when(outputMessage.content()).thenReturn(List.of(content));
        when(content.isOutputText()).thenReturn(true);
        when(content.asOutputText()).thenReturn(outputText);
        when(outputText.text()).thenReturn("Paris is the capital of France.");

        String answer = llmClient.generate(new Prompt("instructions", "question + context"));

        assertThat(answer).isEqualTo("Paris is the capital of France.");
    }

    @Test
    void generate_usesConfiguredModelAndPromptFields() {
        when(responseService.create(any(ResponseCreateParams.class))).thenReturn(response);
        when(response.output()).thenReturn(List.of(outputItem));
        when(outputItem.isMessage()).thenReturn(true);
        when(outputItem.asMessage()).thenReturn(outputMessage);
        when(outputMessage.content()).thenReturn(List.of(content));
        when(content.isOutputText()).thenReturn(true);
        when(content.asOutputText()).thenReturn(outputText);
        when(outputText.text()).thenReturn("answer");

        llmClient.generate(new Prompt("system instructions", "user input text"));

        ArgumentCaptor<ResponseCreateParams> captor = ArgumentCaptor.forClass(ResponseCreateParams.class);
        verify(responseService).create(captor.capture());
        ResponseCreateParams params = captor.getValue();
        assertThat(params.model().orElseThrow().asString()).isEqualTo("gpt-4o-mini");
        assertThat(params.instructions()).contains("system instructions");
        assertThat(params.input().orElseThrow().asText()).isEqualTo("user input text");
    }

    @Test
    void generate_ignoresNonMessageAndNonTextOutputItems() {
        ResponseOutputItem nonMessageItem = org.mockito.Mockito.mock(ResponseOutputItem.class);
        lenient().when(nonMessageItem.isMessage()).thenReturn(false);
        when(responseService.create(any(ResponseCreateParams.class))).thenReturn(response);
        when(response.output()).thenReturn(List.of(nonMessageItem, outputItem));
        when(outputItem.isMessage()).thenReturn(true);
        when(outputItem.asMessage()).thenReturn(outputMessage);
        when(outputMessage.content()).thenReturn(List.of(content));
        when(content.isOutputText()).thenReturn(true);
        when(content.asOutputText()).thenReturn(outputText);
        when(outputText.text()).thenReturn("only this text");

        String answer = llmClient.generate(new Prompt("instructions", "input"));

        assertThat(answer).isEqualTo("only this text");
    }

    @Test
    void generate_sdkThrows_wrapsInAnswerGenerationException() {
        when(responseService.create(any(ResponseCreateParams.class))).thenThrow(new RuntimeException("network error"));

        assertThatThrownBy(() -> llmClient.generate(new Prompt("instructions", "input")))
                .isInstanceOf(AnswerGenerationException.class);
    }

    @Test
    void generate_noTextualOutput_throwsExplicitly() {
        when(responseService.create(any(ResponseCreateParams.class))).thenReturn(response);
        when(response.output()).thenReturn(List.of());

        assertThatThrownBy(() -> llmClient.generate(new Prompt("instructions", "input")))
                .isInstanceOf(AnswerGenerationException.class)
                .hasMessageContaining("no textual output");
    }
}
