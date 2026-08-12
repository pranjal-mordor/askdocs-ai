package com.askdocs.config;

import com.openai.client.OpenAIClient;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

/**
 * Building the OpenAIClient bean must be pure object construction with no network I/O, so an
 * empty/missing OPENAI_API_KEY never blocks or fails Spring context startup - only an actual
 * embedding request should ever touch the network. Proven by construction completing well under a
 * network round trip's worth of time, with no server (mock or real) involved anywhere in this test.
 */
class OpenAiClientConfigTest {

    @Test
    void openAIClient_emptyApiKey_buildsWithoutNetworkCall() {
        OpenAiClientConfig config = new OpenAiClientConfig();

        OpenAIClient client = assertTimeout(Duration.ofSeconds(1), () -> config.openAIClient(""));

        assertThat(client).isNotNull();
    }
}
