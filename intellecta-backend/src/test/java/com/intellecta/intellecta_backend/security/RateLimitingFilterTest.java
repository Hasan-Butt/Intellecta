package com.intellecta.intellecta_backend.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitingFilterTest {

    private static final int LIMIT = 3;

    private RateLimitingFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RateLimitingFilter();
        ReflectionTestUtils.setField(filter, "maxAttempts", LIMIT);
    }

    private MockHttpServletRequest request(String method, String path, String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(ip);
        return request;
    }

    private MockHttpServletResponse send(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertThat(chain.getRequest() == null).as("blocked before the controller").isEqualTo(response.getStatus() == 429);
        return response;
    }

    private void useUpTheLimit(String ip) throws Exception {
        for (int i = 0; i < LIMIT; i++) {
            assertThat(send(request("POST", "/api/auth/login", ip)).getStatus()).isEqualTo(200);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/login", "/api/auth/register", "/api/auth/google"})
    void blocksOnceTheLimitIsReached(String path) throws Exception {
        useUpTheLimit("10.0.0.1");

        MockHttpServletResponse blocked = send(request("POST", path, "10.0.0.1"));

        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isEqualTo("60");
        assertThat(blocked.getContentAsString()).contains("Rate limit exceeded");
    }

    @Test
    void countsEachAddressSeparately() throws Exception {
        useUpTheLimit("10.0.0.1");

        assertThat(send(request("POST", "/api/auth/login", "10.0.0.2")).getStatus()).isEqualTo(200);
    }

    @Test
    void usesTheOriginalClientAddressBehindAProxy() throws Exception {
        useUpTheLimit("10.0.0.1");
        MockHttpServletRequest sameClient = request("POST", "/api/auth/login", "172.16.0.1");
        sameClient.addHeader("X-Forwarded-For", "10.0.0.1, 172.16.0.9");
        MockHttpServletRequest otherClient = request("POST", "/api/auth/login", "10.0.0.1");
        otherClient.addHeader("X-Forwarded-For", "10.0.0.3");

        assertThat(send(sameClient).getStatus()).isEqualTo(429);
        assertThat(send(otherClient).getStatus()).isEqualTo(200);
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/auth/login", "POST,/api/notes"})
    void leavesOtherRequestsAlone(String method, String path) throws Exception {
        useUpTheLimit("10.0.0.1");

        assertThat(send(request(method, path, "10.0.0.1")).getStatus()).isEqualTo(200);
    }

    @Test
    void forgetsAttemptsOlderThanAMinute() throws Exception {
        long now = System.currentTimeMillis();
        Deque<Long> window = new ArrayDeque<>(List.of(now - 120_000, now - 90_000, now - 61_000));
        @SuppressWarnings("unchecked")
        Map<String, Deque<Long>> attempts =
            (Map<String, Deque<Long>>) ReflectionTestUtils.getField(filter, "attempts");
        attempts.put("10.0.0.1", window);

        assertThat(send(request("POST", "/api/auth/login", "10.0.0.1")).getStatus()).isEqualTo(200);
        assertThat(window).hasSize(1);
    }
}
