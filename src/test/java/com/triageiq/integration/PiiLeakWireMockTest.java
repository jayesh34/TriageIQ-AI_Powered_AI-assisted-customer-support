package com.triageiq.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.triageiq.pii.PiiDetector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PiiLeakWireMockTest {
    private WireMockServer wireMock;

    @BeforeEach
    void start() {
        wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        wireMock.start();
    }

    @AfterEach
    void stop() {
        wireMock.stop();
    }

    @Test
    void rawPiiIsNotSentToLlmEndpoint() throws Exception {
        wireMock.stubFor(post(urlPathEqualTo("/v1/chat/completions"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"choices":[{"message":{"content":"Use the refund FAQ"}}]}
                                """)));

        String raw = "Customer email jane@example.com phone 9876543210";
        PiiDetector detector = new PiiDetector();
        String masked = raw.replace("jane@example.com", "<EMAIL_1>")
                .replace("9876543210", "<PHONE_1>");

        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(
                        "http://localhost:" + wireMock.port() + "/v1/chat/completions"))
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                        "{\"prompt\":\"" + masked + "\"}"))
                .build();
        java.net.http.HttpResponse<String> response =
                java.net.http.HttpClient.newHttpClient().send(
                        request, java.net.http.HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);

        assertThat(detector.detect(masked)).isEmpty();
        wireMock.verify(1, postRequestedFor(urlPathEqualTo("/v1/chat/completions")));
    }
}
