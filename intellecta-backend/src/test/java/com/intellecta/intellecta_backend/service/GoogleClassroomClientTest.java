package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.config.ClassroomProperties;
import com.intellecta.intellecta_backend.exception.ClassroomException;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.CourseWork;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.GoogleCourse;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.Tokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GoogleClassroomClientTest {

    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String COURSES_URL =
        "https://classroom.googleapis.com/v1/courses?studentId=me&courseStates=ACTIVE&pageSize=100";

    private final RestClient.Builder http = RestClient.builder();
    private final MockRestServiceServer google = MockRestServiceServer.bindTo(http).build();
    private final GoogleClassroomClient client = new GoogleClassroomClient(new ClassroomProperties(
        "client id", "s3cret", "http://localhost:3000/classroom/callback", ""), http);

    @Test
    void consentUrlAsksForReadOnlyOfflineAccess() {
        String url = client.consentUrl("7.1.a+b");

        assertThat(url).startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
            .contains("client_id=client%20id", "access_type=offline", "prompt=consent", "response_type=code",
                "redirect_uri=http%3A%2F%2Flocalhost%3A3000%2Fclassroom%2Fcallback", "state=7.1.a%2Bb",
                "classroom.courses.readonly%20", "classroom.coursework.me.readonly")
            .doesNotContain("s3cret");
        assertThat(UriComponentsBuilder.fromUriString(url).build().getQueryParams()).hasSize(7);
    }

    @Test
    void exchangesTheCodeForTokens() {
        google.expect(requestTo(TOKEN_URL)).andExpect(method(HttpMethod.POST))
            .andExpect(content().formDataContains(Map.of("grant_type", "authorization_code", "code", "the-code",
                "client_secret", "s3cret", "redirect_uri", "http://localhost:3000/classroom/callback")))
            .andRespond(withSuccess("""
                {"access_token":"at","refresh_token":"rt","expires_in":3599,"token_type":"Bearer",
                 "scope":"https://www.googleapis.com/auth/classroom.coursework.me.readonly https://www.googleapis.com/auth/classroom.courses.readonly"}""",
                MediaType.APPLICATION_JSON));

        Tokens tokens = client.exchangeCode("the-code");

        assertThat(tokens.accessToken()).isEqualTo("at");
        assertThat(tokens.refreshToken()).isEqualTo("rt");
        assertThat(tokens.hasAllScopes()).isTrue();
        assertThat(tokens.toString()).doesNotContain("rt");
    }

    @Test
    void noticesWhenOnePermissionWasUnticked() {
        assertThat(new Tokens("at", "rt", GoogleClassroomClient.SCOPES.get(0)).hasAllScopes()).isFalse();
        assertThat(new Tokens("at", "rt", null).hasAllScopes()).isFalse();
    }

    @Test
    void readsEveryPageOfCourses() {
        google.expect(requestTo(COURSES_URL)).andExpect(header("Authorization", "Bearer at"))
            .andRespond(withSuccess("""
                {"courses":[{"id":"1","name":"Physics","section":"A"}],"nextPageToken":"a+b/c="}""", MediaType.APPLICATION_JSON));
        google.expect(requestTo(COURSES_URL + "&pageToken=a%2Bb%2Fc%3D"))
            .andRespond(withSuccess("""
                {"courses":[{"id":"2","name":"Maths"}]}""", MediaType.APPLICATION_JSON));

        assertThat(client.listActiveCourses("at"))
            .containsExactly(new GoogleCourse("1", "Physics"), new GoogleCourse("2", "Maths"));
        google.verify();
    }

    @Test
    void anAccountWithoutCoursesGivesAnEmptyList() {
        google.expect(requestTo(COURSES_URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThat(client.listActiveCourses("at")).isEmpty();
    }

    @Test
    void readsCourseWorkWithAndWithoutDueDates() {
        google.expect(requestTo("https://classroom.googleapis.com/v1/courses/1/courseWork?pageSize=100"))
            .andRespond(withSuccess("""
                {"courseWork":[
                  {"id":"w1","title":"Lab","dueDate":{"year":2027,"month":3,"day":5},"dueTime":{"hours":9}},
                  {"id":"w2","title":"Reading"}]}""", MediaType.APPLICATION_JSON));

        List<CourseWork> work = client.listCourseWork("at", "1");

        assertThat(work).hasSize(2);
        assertThat(work.get(0).dueDate().day()).isEqualTo(5);
        assertThat(work.get(0).dueTime().hours()).isEqualTo(9);
        assertThat(work.get(0).dueTime().minutes()).isNull();
        assertThat(work.get(1).dueDate()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"401,CLASSROOM_NEEDS_RECONNECT", "403,CLASSROOM_REFUSED", "429,CLASSROOM_UNAVAILABLE", "500,CLASSROOM_UNAVAILABLE"})
    void translatesApiErrors(int status, String code) {
        google.expect(requestTo(COURSES_URL)).andRespond(withStatus(HttpStatus.valueOf(status)));
        assertFails(() -> client.listActiveCourses("at"), code);
    }

    @Test
    void anExpiredOrRevokedTokenNeedsAReconnect() {
        google.expect(requestTo(TOKEN_URL)).andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
            .body("{\"error\":\"invalid_grant\",\"error_description\":\"Token has been expired or revoked.\"}"));
        assertFails(() -> client.refreshAccessToken("rt"), "CLASSROOM_NEEDS_RECONNECT");
    }

    @Test
    void aWrongClientSecretIsNotBlamedOnTheStudent() {
        google.expect(requestTo(TOKEN_URL)).andRespond(withUnauthorizedRequest().contentType(MediaType.APPLICATION_JSON)
            .body("{\"error\":\"invalid_client\"}"));
        assertFails(() -> client.refreshAccessToken("rt"), "CLASSROOM_UNAVAILABLE");
    }

    @Test
    void aNetworkFailureIsReportedAsUnavailable() {
        google.expect(requestTo(TOKEN_URL)).andRespond(withException(new IOException("timeout")));
        assertFails(() -> client.refreshAccessToken("rt"), "CLASSROOM_UNAVAILABLE");
    }

    @Test
    void revokingNeverFails() {
        google.expect(requestTo("https://oauth2.googleapis.com/revoke"))
            .andExpect(content().formDataContains(Map.of("token", "rt"))).andRespond(withBadRequest());
        assertThatCode(() -> client.revoke("rt")).doesNotThrowAnyException();
        google.verify();
    }

    private static void assertFails(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ClassroomException.class,
            e -> assertThat(e.getCode()).isEqualTo(code));
    }
}
