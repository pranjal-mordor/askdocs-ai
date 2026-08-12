package com.askdocs.ai;

import com.askdocs.ai.embedding.EmbeddingClient;
import com.askdocs.ai.llm.LlmClient;
import com.askdocs.ai.prompt.Prompt;
import com.askdocs.document.entity.DocumentChunk;
import com.askdocs.document.repository.DocumentChunkRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Proves the complete internal RAG generation flow end to end: question -> real question embedding
 * (via a deterministic fake EmbeddingClient) -> real pgvector retrieval (real RetrievalServiceImpl,
 * real DocumentChunkRepository, real PostgreSQL) -> real PromptBuilderImpl -> a deterministic fake
 * LlmClient (never real OpenAI) -> AnswerResult. Everything except the two OpenAI SDK boundaries
 * (embedding + LLM) is the real production wiring, mirroring RetrievalServiceIntegrationTest's
 * established pattern. Skips cleanly (does not fail) if PostgreSQL + pgvector is not reachable.
 */
@SpringBootTest
class RagAnswerServiceIntegrationTest {

    private static final String DB_URL = System.getenv().getOrDefault("ASKDOCS_DB_URL", "jdbc:postgresql://localhost:5432/askdocs");
    private static final String DB_USERNAME = System.getenv().getOrDefault("ASKDOCS_DB_USERNAME", "askdocs");
    private static final String DB_PASSWORD = System.getenv("ASKDOCS_DB_PASSWORD");

    private static final String QUESTION = "What is the refund policy?";

    /** Captured by the fake LlmClient so the test can assert on the exact prompt the real pipeline built. */
    private static final AtomicReference<Prompt> CAPTURED_PROMPT = new AtomicReference<>();

    @Autowired
    private RagAnswerService ragAnswerService;

    @Autowired
    private DocumentChunkRepository documentChunkRepository;

    private UUID documentId;

    @DynamicPropertySource
    static void topKProperty(DynamicPropertyRegistry registry) {
        // Forces topK=1 so this test can prove, in one assertion, that only the closest of the two
        // persisted chunks reaches the prompt/citations - both limiting and ordering at once.
        registry.add("askdocs.retrieval.top-k", () -> 1);
    }

    @BeforeAll
    static void requireReachablePostgres() {
        boolean reachable;
        try (Connection connection = DriverManager.getConnection(DB_URL, DB_USERNAME, DB_PASSWORD)) {
            reachable = connection.isValid(2);
        } catch (Exception e) {
            reachable = false;
        }
        assumeTrue(reachable, "Skipping: PostgreSQL + pgvector not reachable at " + DB_URL
                + ". Run `docker compose up -d` with ASKDOCS_DB_PASSWORD set to exercise this test.");
    }

    @AfterEach
    void cleanUp() {
        CAPTURED_PROMPT.set(null);
        if (documentId != null) {
            documentChunkRepository.findByDocumentIdOrderByChunkIndex(documentId)
                    .forEach(documentChunkRepository::delete);
        }
    }

    @Test
    void answer_realRetrievalIntoPromptBuilderIntoFakeLlmClient_producesExpectedCitations() {
        documentId = UUID.randomUUID();
        DocumentChunk closest = persistChunk(documentId, 2, 1, "Refunds are issued within 30 days.", questionEmbedding());
        persistChunk(documentId, 5, 2, "Unrelated shipping information.", orthogonalTo(questionEmbedding()));

        AnswerResult result = ragAnswerService.answer(documentId, QUESTION);

        assertThat(result.answerText()).isEqualTo("FAKE_LLM_ANSWER referencing [Source 1]");
        assertThat(result.citations()).containsExactly(new Citation(2, 1));

        Prompt prompt = CAPTURED_PROMPT.get();
        assertThat(prompt).isNotNull();
        assertThat(prompt.input())
                .contains(QUESTION)
                .contains("[Source 1]")
                .contains("Page: 2")
                .contains("Chunk: 1")
                .contains("Refunds are issued within 30 days.")
                .doesNotContain("Unrelated shipping information.");
    }

    private DocumentChunk persistChunk(UUID documentId, int pageNumber, int chunkIndex, String text, float[] embedding) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(documentId);
        chunk.setPageNumber(pageNumber);
        chunk.setChunkIndex(chunkIndex);
        chunk.setText(text);
        chunk.setTokenCount(1);
        chunk.setEmbedding(embedding);
        chunk.setCreatedAt(Instant.now());
        return documentChunkRepository.saveAndFlush(chunk);
    }

    private static float[] questionEmbedding() {
        float[] vector = new float[1536];
        vector[0] = 1f;
        return vector;
    }

    private static float[] orthogonalTo(float[] vector) {
        float[] result = new float[1536];
        result[1] = 1f;
        return result;
    }

    @TestConfiguration
    static class DeterministicAiBoundaryConfig {

        @Bean
        @Primary
        EmbeddingClient deterministicEmbeddingClient() {
            Map<String, float[]> knownQuestions = Map.of(QUESTION, questionEmbedding());
            return texts -> texts.stream().map(text -> {
                float[] embedding = knownQuestions.get(text);
                if (embedding == null) {
                    throw new IllegalStateException("No deterministic embedding configured for: " + text);
                }
                return embedding;
            }).toList();
        }

        @Bean
        @Primary
        LlmClient deterministicLlmClient() {
            return prompt -> {
                CAPTURED_PROMPT.set(prompt);
                return "FAKE_LLM_ANSWER referencing [Source 1]";
            };
        }
    }
}
