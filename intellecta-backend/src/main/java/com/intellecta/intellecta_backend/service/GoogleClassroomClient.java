package com.intellecta.intellecta_backend.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.intellecta.intellecta_backend.config.ClassroomProperties;
import com.intellecta.intellecta_backend.exception.ClassroomException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/** The only class that talks to Google. Uses the two read-only Classroom scopes. */
@Slf4j
@Component
public class GoogleClassroomClient {

    static final List<String> SCOPES = List.of(
        "https://www.googleapis.com/auth/classroom.courses.readonly",
        "https://www.googleapis.com/auth/classroom.coursework.me.readonly");

    private static final String AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String REVOKE_URL = "https://oauth2.googleapis.com/revoke";
    private static final String API_URL = "https://classroom.googleapis.com/v1";
    private static final int PAGE_SIZE = 100;

    private final ClassroomProperties properties;
    private final RestClient http;

    @Autowired
    public GoogleClassroomClient(ClassroomProperties properties) {
        this(properties, RestClient.builder().requestFactory(timeouts()));
    }

    GoogleClassroomClient(ClassroomProperties properties, RestClient.Builder http) {
        this.properties = properties;
        this.http = http.build();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tokens(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("refresh_token") String refreshToken,
                         @JsonProperty("scope") String scope) {

        /** Google lets people untick individual permissions on the consent screen. */
        public boolean hasAllScopes() {
            return scope != null && Arrays.asList(scope.split(" ")).containsAll(SCOPES);
        }

        @Override
        public String toString() {
            return "Tokens[hidden]";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GoogleCourse(String id, String name) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DueDate(int year, int month, int day) {}

    /** Google leaves out fields that are zero, so 9:00 arrives without minutes. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DueTime(Integer hours, Integer minutes) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CourseWork(String id, String title, DueDate dueDate, DueTime dueTime) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CoursePage(List<GoogleCourse> courses, String nextPageToken) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CourseWorkPage(List<CourseWork> courseWork, String nextPageToken) {}

    public String consentUrl(String state) {
        return UriComponentsBuilder.fromUriString(AUTH_URL)
            .queryParam("client_id", "{clientId}")
            .queryParam("redirect_uri", "{redirectUri}")
            .queryParam("response_type", "code")
            .queryParam("scope", "{scope}")
            // Both are needed for Google to return a refresh token every time.
            .queryParam("access_type", "offline")
            .queryParam("prompt", "consent")
            .queryParam("state", "{state}")
            .encode()
            .buildAndExpand(properties.clientId(), properties.redirectUri(), String.join(" ", SCOPES), state)
            .toUriString();
    }

    public Tokens exchangeCode(String code) {
        MultiValueMap<String, String> form = credentials("authorization_code");
        form.add("code", code);
        form.add("redirect_uri", properties.redirectUri());
        return requestTokens(form, () -> ClassroomException.connectFailed(
            "Google did not accept the sign-in. Please try connecting again."));
    }

    /** @throws ClassroomException NEEDS_RECONNECT if the token expired or access was revoked */
    public String refreshAccessToken(String refreshToken) {
        MultiValueMap<String, String> form = credentials("refresh_token");
        form.add("refresh_token", refreshToken);
        return requestTokens(form, ClassroomException::needsReconnect).accessToken();
    }

    /** Best effort: disconnecting must work even when Google is down or access is already gone. */
    public void revoke(String token) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("token", token);
        try {
            http.post().uri(REVOKE_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Google did not confirm revoking a Classroom token: {}", describe(e));
        }
    }

    public List<GoogleCourse> listActiveCourses(String accessToken) {
        return allPages(accessToken, CoursePage.class, CoursePage::courses, CoursePage::nextPageToken,
            UriComponentsBuilder.fromUriString(API_URL + "/courses")
                .queryParam("studentId", "me")
                .queryParam("courseStates", "ACTIVE"));
    }

    public List<CourseWork> listCourseWork(String accessToken, String courseId) {
        return allPages(accessToken, CourseWorkPage.class, CourseWorkPage::courseWork, CourseWorkPage::nextPageToken,
            UriComponentsBuilder.fromUriString(API_URL).pathSegment("courses", courseId, "courseWork"));
    }

    private <P, T> List<T> allPages(String accessToken, Class<P> pageType, Function<P, List<T>> items,
                                    Function<P, String> nextToken, UriComponentsBuilder url) {
        List<T> all = new ArrayList<>();
        String pageToken = null;
        do {
            UriComponentsBuilder page = url.cloneBuilder().queryParam("pageSize", PAGE_SIZE);
            if (pageToken != null) page.queryParam("pageToken", "{pageToken}");
            P result = get(accessToken, pageType, page, pageToken);
            if (items.apply(result) != null) all.addAll(items.apply(result));
            pageToken = nextToken.apply(result);
        } while (pageToken != null && !pageToken.isEmpty());
        return all;
    }

    private <P> P get(String accessToken, Class<P> type, UriComponentsBuilder url, String pageToken) {
        try {
            P body = http.get()
                .uri(pageToken == null ? url.encode().build().toUri() : url.encode().buildAndExpand(pageToken).toUri())
                .headers(h -> h.setBearerAuth(accessToken))
                .retrieve().body(type);
            if (body == null) throw ClassroomException.googleUnavailable();
            return body;
        } catch (RestClientResponseException e) {
            log.warn("Google Classroom request failed: {}", describe(e));
            throw switch (e.getStatusCode().value()) {
                case 401 -> ClassroomException.needsReconnect();
                case 403 -> ClassroomException.googleRefused();
                default -> ClassroomException.googleUnavailable();
            };
        } catch (RestClientException e) {
            log.warn("Google Classroom request failed: {}", describe(e));
            throw ClassroomException.googleUnavailable();
        }
    }

    private Tokens requestTokens(MultiValueMap<String, String> form,
                                 java.util.function.Supplier<ClassroomException> onRejectedGrant) {
        try {
            Tokens tokens = http.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(Tokens.class);
            if (tokens == null || tokens.accessToken() == null) throw ClassroomException.googleUnavailable();
            return tokens;
        } catch (RestClientResponseException e) {
            log.warn("Google token request failed: {}", describe(e));
            // Any other 4xx (such as invalid_client) is a server setup problem that
            // reconnecting would not fix.
            throw e.getResponseBodyAsString().contains("invalid_grant")
                ? onRejectedGrant.get() : ClassroomException.googleUnavailable();
        } catch (RestClientException e) {
            log.warn("Google token request failed: {}", describe(e));
            throw ClassroomException.googleUnavailable();
        }
    }

    private MultiValueMap<String, String> credentials(String grantType) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("grant_type", grantType);
        return form;
    }

    /** Status or error type only, because messages and bodies can contain tokens. */
    private static String describe(RestClientException e) {
        return e instanceof RestClientResponseException r
            ? "HTTP " + r.getStatusCode().value() : e.getClass().getSimpleName();
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}
