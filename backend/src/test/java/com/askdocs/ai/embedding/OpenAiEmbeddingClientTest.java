package com.askdocs.ai.embedding;

import com.askdocs.exception.DocumentProcessingException;
import com.openai.client.OpenAIClient;
import com.openai.models.embeddings.CreateEmbeddingResponse;
import com.openai.models.embeddings.Embedding;
import com.openai.models.embeddings.EmbeddingCreateParams;
import com.openai.services.blocking.EmbeddingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Mocks the OpenAI SDK boundary (OpenAIClient/EmbeddingService) so this suite never makes a real
 * network call; CreateEmbeddingResponse/Embedding are real SDK value objects built via their own
 * builders, since they are effectively-final data classes representing the wire response shape.
 */
@ExtendWith(MockitoExtension.class)
class OpenAiEmbeddingClientTest {

    @Mock
    private OpenAIClient openAIClient;

    @Mock
    private EmbeddingService embeddingService;

    private OpenAiEmbeddingClient client;

    @BeforeEach
    void setUp() {
        lenient().when(openAIClient.embeddings()).thenReturn(embeddingService);
        client = new OpenAiEmbeddingClient(openAIClient, "text-embedding-3-small");
    }

    @Test
    void embed_success_returnsFloatArraysInInputOrder() {
        when(embeddingService.create(any(EmbeddingCreateParams.class)))
                .thenReturn(response(embeddingOf(1, vectorOf(2f)), embeddingOf(0, vectorOf(1f))));

        List<float[]> result = client.embed(List.of("first", "second"));

        assertThat(result).hasSize(2);
        assertThat(result.get(0)).containsExactly(vectorOf(1f));
        assertThat(result.get(1)).containsExactly(vectorOf(2f));
    }

    @Test
    void embed_usesConfiguredModelAndInputTexts() {
        when(embeddingService.create(any(EmbeddingCreateParams.class)))
                .thenReturn(response(embeddingOf(0, vectorOf(1f))));

        client.embed(List.of("only text"));

        ArgumentCaptor<EmbeddingCreateParams> captor = ArgumentCaptor.forClass(EmbeddingCreateParams.class);
        verify(embeddingService).create(captor.capture());
        EmbeddingCreateParams params = captor.getValue();
        assertThat(params.model().asString()).isEqualTo("text-embedding-3-small");
        assertThat(params.input().asArrayOfStrings()).containsExactly("only text");
    }

    @Test
    void embed_emptyInput_doesNotCallOpenAi() {
        List<float[]> result = client.embed(List.of());

        assertThat(result).isEmpty();
        verifyNoInteractions(embeddingService);
    }

    @Test
    void embed_unexpectedDimensionCount_throws() {
        when(embeddingService.create(any(EmbeddingCreateParams.class)))
                .thenReturn(response(embeddingOf(0, new float[10])));

        assertThatThrownBy(() -> client.embed(List.of("text")))
                .isInstanceOf(DocumentProcessingException.class)
                .hasMessageContaining("dimensions");
    }

    @Test
    void embed_mismatchedResultCount_throws() {
        when(embeddingService.create(any(EmbeddingCreateParams.class)))
                .thenReturn(response(embeddingOf(0, vectorOf(1f))));

        assertThatThrownBy(() -> client.embed(List.of("a", "b")))
                .isInstanceOf(DocumentProcessingException.class);
    }

    @Test
    void embed_sdkThrows_wrapsInDocumentProcessingException() {
        when(embeddingService.create(any(EmbeddingCreateParams.class)))
                .thenThrow(new RuntimeException("network error"));

        assertThatThrownBy(() -> client.embed(List.of("text")))
                .isInstanceOf(DocumentProcessingException.class);
    }

    private static float[] vectorOf(float marker) {
        float[] result = new float[1536];
        result[0] = marker;
        return result;
    }

    private static Embedding embeddingOf(long index, float[] values) {
        List<Float> floats = new ArrayList<>(values.length);
        for (float value : values) {
            floats.add(value);
        }
        return Embedding.builder().embedding(floats).index(index).build();
    }

    private static CreateEmbeddingResponse response(Embedding... embeddings) {
        return CreateEmbeddingResponse.builder()
                .data(List.of(embeddings))
                .model("text-embedding-3-small")
                .usage(CreateEmbeddingResponse.Usage.builder().promptTokens(0).totalTokens(0).build())
                .build();
    }
}
