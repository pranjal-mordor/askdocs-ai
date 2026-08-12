package com.askdocs.ai.embedding;

import com.askdocs.exception.DocumentProcessingException;
import com.openai.client.OpenAIClient;
import com.openai.models.embeddings.CreateEmbeddingResponse;
import com.openai.models.embeddings.Embedding;
import com.openai.models.embeddings.EmbeddingCreateParams;
import com.openai.models.embeddings.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
public class OpenAiEmbeddingClient implements EmbeddingClient {

    private static final int EXPECTED_DIMENSIONS = 1536;

    private final OpenAIClient openAIClient;
    private final String model;

    public OpenAiEmbeddingClient(OpenAIClient openAIClient,
                                  @Value("${askdocs.embedding.model}") String model) {
        this.openAIClient = openAIClient;
        this.model = model;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }

        EmbeddingCreateParams params = EmbeddingCreateParams.builder()
                .model(EmbeddingModel.of(model))
                .inputOfArrayOfStrings(texts)
                .build();

        CreateEmbeddingResponse response;
        try {
            response = openAIClient.embeddings().create(params);
        } catch (RuntimeException e) {
            throw new DocumentProcessingException("Failed to generate embeddings via OpenAI.", e);
        }

        List<Embedding> data = response.data();
        if (data.size() != texts.size()) {
            throw new DocumentProcessingException(
                    "OpenAI returned " + data.size() + " embeddings for " + texts.size() + " inputs.", null);
        }

        return data.stream()
                .sorted(Comparator.comparingLong(Embedding::index))
                .map(this::toFloatArray)
                .toList();
    }

    private float[] toFloatArray(Embedding embedding) {
        List<Float> values = embedding.embedding();
        if (values.size() != EXPECTED_DIMENSIONS) {
            throw new DocumentProcessingException(
                    "OpenAI returned an embedding with " + values.size() + " dimensions; expected "
                            + EXPECTED_DIMENSIONS + ".", null);
        }

        float[] result = new float[values.size()];
        for (int i = 0; i < values.size(); i++) {
            result[i] = values.get(i);
        }
        return result;
    }
}
