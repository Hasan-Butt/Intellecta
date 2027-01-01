package com.intellecta.intellecta_backend.ai;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs the real SDK against a local server that answers like the Claude API. */
class AnthropicProviderTest {

    record Capital(String city) {}

    private static final AiRequest<Capital> REQUEST = new AiRequest<>("Name the capital.", "Pakistan", Capital.class);
    private static final AiRequest<Capital> PDF_REQUEST =
        new AiRequest<>("Name the capital.", "Pakistan", "%PDF-1".getBytes(), Capital.class);

    private HttpServer server;
    private AnthropicProvider provider;
    private int status = 200;
    private String response;
    private String sentBody;
    private String sentKey;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/messages", exchange -> {
            sentBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            sentKey = exchange.getRequestHeaders().getFirst("Authorization");
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("content-type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        provider = new AnthropicProvider(new AiProperties("anthropic", "test-key", "claude-opus-5-6", 20),
            () -> AnthropicOkHttpClient.builder().apiKey("test-key").maxRetries(0)
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build());
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private static String message(String stopReason, String text) {
        return """
            {"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-6","stop_sequence":null,
             "stop_reason":"%s","content":[{"type":"text","text":"%s","citations":null}],
             "usage":{"input_tokens":10,"output_tokens":5}}
            """.formatted(stopReason, text.replace("\"", "\\\""));
    }

    @Test
    void sendsTheMaterialAndReadsTheStructuredAnswer() {
        response = message("end_turn", "{\"city\":\"Islamabad\"}");

        assertThat(provider.generate(REQUEST)).isEqualTo(new Capital("Islamabad"));
        assertThat(sentKey).isEqualTo("Bearer test-key");
        assertThat(sentBody).contains("claude-opus-5-6", "Name the capital.", "Pakistan", "json_schema", "\"city\"");
    }

    @Test
    void sendsAPdfAsADocument() {
        response = message("end_turn", "{\"city\":\"Islamabad\"}");

        provider.generate(PDF_REQUEST);

        assertThat(sentBody).contains("\"type\":\"document\"", "application/pdf",
            Base64.getEncoder().encodeToString("%PDF-1".getBytes()));
    }

    @Test
    void aPdfTheServiceCannotOpenIsTheDocumentsFault() {
        status = 400;
        response = "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"password\"}}";

        assertThatThrownBy(() -> provider.generate(PDF_REQUEST))
            .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getCode()).isEqualTo("AI_NO_ANSWER"));
        assertUnavailable();
    }

    @ParameterizedTest
    @ValueSource(strings = {"refusal", "max_tokens", "schema_enforcement_failed"})
    void anAnswerThatWasCutShortIsNotUsed(String stopReason) {
        response = message(stopReason, "{\"city\":\"Isla");

        assertThatThrownBy(() -> provider.generate(REQUEST))
            .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getCode()).isEqualTo("AI_NO_ANSWER"));
    }

    @Test
    void anAnswerInTheWrongFormatIsReportedAsUnavailable() {
        response = message("end_turn", "Islamabad");

        assertUnavailable();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 429, 500, 529})
    void serviceErrorsNeverShowTheirDetailsToTheStudent(int httpStatus) {
        status = httpStatus;
        response = "{\"type\":\"error\",\"error\":{\"type\":\"some_error\",\"message\":\"internal detail\"}}";

        assertUnavailable();
    }

    @Test
    void anUnreachableServiceIsReported() {
        server.stop(0);

        assertUnavailable();
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> provider.generate(REQUEST)).isInstanceOfSatisfying(AiException.class, e -> {
            assertThat(e.getCode()).isEqualTo("AI_UNAVAILABLE");
            assertThat(e.getMessage()).doesNotContain("internal detail");
        });
    }
}
