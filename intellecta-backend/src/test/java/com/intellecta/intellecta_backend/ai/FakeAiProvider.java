package com.intellecta.intellecta_backend.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/** Used by tests that set ai.provider=fake. Answers with JSON set by the test, in the structure the request asks for. */
@Component
public class FakeAiProvider implements AiProvider {

    public volatile String answer;
    public volatile AiException failure;
    public volatile AiRequest<?> lastRequest;

    public void reset(String answer) {
        this.answer = answer;
        failure = null;
        lastRequest = null;
    }

    @Override
    public String id() {
        return "fake";
    }

    @Override
    public <T> T generate(AiRequest<T> request) {
        lastRequest = request;
        if (failure != null) throw failure;
        try {
            return new ObjectMapper().readValue(answer, request.answerType());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
