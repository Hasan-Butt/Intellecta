package com.intellecta.intellecta_backend.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaBase64PdfSource;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.function.Supplier;

/** Claude, through Anthropic's Java SDK. */
@Slf4j
@Component
public class AnthropicProvider implements AiProvider {

    private static final long MAX_TOKENS = 16_000;
    // One retry, so a student waits two minutes at most.
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_RETRIES = 1;

    private final AiProperties properties;
    private final Supplier<AnthropicClient> newClient;
    private AnthropicClient client;

    @Autowired
    public AnthropicProvider(AiProperties properties) {
        this(properties, () -> AnthropicOkHttpClient.builder()
            .apiKey(properties.apiKey()).timeout(TIMEOUT).maxRetries(MAX_RETRIES).build());
    }

    AnthropicProvider(AiProperties properties, Supplier<AnthropicClient> newClient) {
        this.properties = properties;
        this.newClient = newClient;
    }

    @Override
    public String id() {
        return "anthropic";
    }

    @Override
    public <T> T generate(AiRequest<T> request) {
        StructuredMessageCreateParams<T> params = MessageCreateParams.builder()
            .model(properties.model())
            .maxTokens(MAX_TOKENS)
            .system(request.instructions())
            .addUserMessageOfContentBlockParams(contentOf(request))
            // Lets another Claude model answer when a safety filter wrongly stops the first one.
            .fallbacksDefault()
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .outputConfig(request.answerType(), BetaOutputConfig.Effort.LOW)
            .build();
        try {
            return answerOf(client().beta().messages().create(params));
        } catch (UnauthorizedException | PermissionDeniedException e) {
            log.error("The AI service rejected AI_API_KEY (HTTP {})", e.statusCode());
            throw AiException.unavailable();
        } catch (RateLimitException e) {
            log.warn("The AI service is rate limiting this server");
            throw AiException.unavailable();
        } catch (BadRequestException e) {
            log.warn("The AI service refused a request: {}", e.getMessage());
            // Usually a PDF it cannot open, such as one with a password.
            throw request.pdf() != null ? AiException.noAnswer() : AiException.unavailable();
        } catch (AnthropicException e) {
            log.warn("AI request failed: {}", e.getClass().getSimpleName());
            throw AiException.unavailable();
        }
    }

    private static List<BetaContentBlockParam> contentOf(AiRequest<?> request) {
        BetaContentBlockParam text = BetaContentBlockParam.ofText(request.material());
        if (request.pdf() == null) return List.of(text);
        String pdf = Base64.getEncoder().encodeToString(request.pdf());
        return List.of(BetaContentBlockParam.ofDocument(BetaBase64PdfSource.builder().data(pdf).build()), text);
    }

    private static <T> T answerOf(StructuredMessage<T> message) {
        BetaStopReason stop = message.stopReason().orElse(null);
        if (!BetaStopReason.END_TURN.equals(stop)) {
            log.warn("The AI stopped without a full answer: {}", stop);
            throw AiException.noAnswer();
        }
        return message.content().stream()
            .flatMap(block -> block.text().stream())
            .reduce((earlier, last) -> last)
            .orElseThrow(AiException::noAnswer)
            .text();
    }

    /** Created on first use, so the app starts without a key. */
    private synchronized AnthropicClient client() {
        if (client == null) client = newClient.get();
        return client;
    }
}
