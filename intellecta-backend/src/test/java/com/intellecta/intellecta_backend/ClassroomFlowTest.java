package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.exception.ClassroomException;
import com.intellecta.intellecta_backend.model.ClassroomConnection;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.ClassroomConnectionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.service.ClassroomOAuthState;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.*;
import com.intellecta.intellecta_backend.util.JwtUtil;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The whole feature through HTTP and a real database. Only the calls to Google are replaced. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClassroomFlowTest {

    private static final String ZONE = "Asia/Karachi"; // UTC+5
    private static final String ALL_SCOPES = "https://www.googleapis.com/auth/classroom.courses.readonly "
        + "https://www.googleapis.com/auth/classroom.coursework.me.readonly";

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ClassroomConnectionRepository connectionRepository;
    @Autowired private ClassroomOAuthState oauthState;
    @Autowired private JwtUtil jwtUtil;
    @MockitoBean private GoogleClassroomClient google;

    private User user;
    private final LocalDate soon = LocalDate.now(ZoneId.of(ZONE)).plusDays(10);

    @BeforeEach
    void createStudent() {
        user = newStudent();
        when(google.exchangeCode("code")).thenReturn(new Tokens("access", "refresh-secret", ALL_SCOPES));
        when(google.refreshAccessToken("refresh-secret")).thenReturn("access");
    }

    private User newStudent() {
        return userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT"));
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(request);
    }

    private ResultActions callback(String state) throws Exception {
        return send(post("/api/classroom/callback"), "{\"code\":\"code\",\"state\":\"" + state + "\"}");
    }

    private void connect() throws Exception {
        callback(oauthState.issue(user.getId())).andExpect(status().isOk());
    }

    private ResultActions sync() throws Exception {
        return send(post("/api/classroom/sync"), "{\"timeZone\":\"" + ZONE + "\"}");
    }

    private void googleHas(String courseId, String courseName, CourseWork... work) {
        when(google.listActiveCourses("access")).thenReturn(List.of(new GoogleCourse(courseId, courseName)));
        when(google.listCourseWork("access", courseId)).thenReturn(List.of(work));
    }

    private static CourseWork work(String id, String title, LocalDate due) {
        return new CourseWork(id, title, new DueDate(due.getYear(), due.getMonthValue(), due.getDayOfMonth()), null);
    }

    private ResultActions courses() throws Exception {
        return send(get("/api/courses/user/" + user.getId()), null);
    }

    private <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    private ResultActions exams() throws Exception {
        int subjectId = read(send(get("/api/subjects/user/" + user.getId()), null), "$[0].id");
        return send(get("/api/exams/subject/" + subjectId), null);
    }

    @Test
    void importsIntoTheScheduleTheCoverageDropdownAndTheExamCountdowns() throws Exception {
        connect();
        googleHas("g1", "Physics", work("w1", "Midterm", soon), work("w2", "Essay", soon.plusDays(5)),
            new CourseWork("w3", "Reading, no due date", null, null), work("w4", "Old quiz", soon.minusDays(60)));

        sync().andExpect(status().isOk())
            .andExpect(jsonPath("$.coursesAdded").value(1)).andExpect(jsonPath("$.deadlinesAdded").value(2));

        courses().andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].courseName").value("Physics"))
            .andExpect(jsonPath("$[0].examDate").value(soon.toString()));
        send(get("/api/subjects/user/" + user.getId()), null)
            .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].name").value("Physics"));
        exams().andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].name").value("Midterm")).andExpect(jsonPath("$[1].name").value("Essay"));
        send(get("/api/classroom/status"), null).andExpect(jsonPath("$.status").value("CONNECTED"))
            .andExpect(jsonPath("$.lastSyncedAt").isNotEmpty());
    }

    @Test
    void syncingAgainAddsNothingAndFollowsMovedDeadlines() throws Exception {
        connect();
        googleHas("g1", "Physics", work("w1", "Midterm", soon));
        sync();

        sync().andExpect(jsonPath("$.coursesAdded").value(0)).andExpect(jsonPath("$.deadlinesAdded").value(0))
            .andExpect(jsonPath("$.deadlinesUpdated").value(0));

        googleHas("g1", "Physics", work("w1", "Midterm", soon.plusDays(3)));
        sync().andExpect(jsonPath("$.deadlinesUpdated").value(1));

        exams().andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].examDate").value(soon.plusDays(3).toString()));
        courses().andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].examDate").value(soon.plusDays(3).toString()));
    }

    @Test
    void usesTheStudentsOwnCalendarForDueTimes() throws Exception {
        connect();
        // 20:30 UTC is 01:30 the next day in Karachi.
        googleHas("g1", "Physics", new CourseWork("w1", "Lab",
            new DueDate(soon.getYear(), soon.getMonthValue(), soon.getDayOfMonth()), new DueTime(20, 30)));
        sync();
        exams().andExpect(jsonPath("$[0].examDate").value(soon.plusDays(1).toString()));
    }

    @Test
    void joinsACourseTheStudentAlreadyAddedAndKeepsItsExamDate() throws Exception {
        String ownDate = soon.plusDays(40).toString();
        send(post("/api/courses/user/" + user.getId()),
            "{\"courseName\":\"physics\",\"examDate\":\"" + ownDate + "\",\"difficulty\":\"HARD\",\"plannedHoursPerDay\":2}")
            .andExpect(status().isOk());
        connect();
        googleHas("g1", "Physics", work("w1", "Midterm", soon));

        sync().andExpect(jsonPath("$.coursesAdded").value(0)).andExpect(jsonPath("$.deadlinesAdded").value(1));

        courses().andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].examDate").value(ownDate))
            .andExpect(jsonPath("$[0].difficulty").value("HARD"));
    }

    @Test
    void doesNotBringBackWhatTheStudentDeleted() throws Exception {
        connect();
        googleHas("g1", "Physics", work("w1", "Midterm", soon), work("w2", "Essay", soon));
        sync();
        int examId = read(exams(), "$[0].id");
        send(delete("/api/exams/" + examId), null).andExpect(status().isNoContent());
        sync().andExpect(jsonPath("$.deadlinesAdded").value(0));
        exams().andExpect(jsonPath("$.length()").value(1));

        int courseId = read(courses(), "$[0].id");
        send(delete("/api/courses/user/" + user.getId() + "/" + courseId), null).andExpect(status().is2xxSuccessful());
        sync().andExpect(status().isOk()).andExpect(jsonPath("$.coursesAdded").value(0));
        courses().andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void reconnectingAfterADisconnectDoesNotDuplicate() throws Exception {
        connect();
        googleHas("g1", "Physics", work("w1", "Midterm", soon));
        sync();

        send(delete("/api/classroom"), null).andExpect(status().isNoContent());

        verify(google).revoke("refresh-secret");
        assertThat(connectionRepository.findByUserId(user.getId())).isEmpty();
        send(get("/api/classroom/status"), null).andExpect(jsonPath("$.status").value("NOT_CONNECTED"));
        sync().andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CLASSROOM_NOT_CONNECTED"));
        exams().andExpect(jsonPath("$.length()").value(1));

        connect();
        sync().andExpect(jsonPath("$.coursesAdded").value(0)).andExpect(jsonPath("$.deadlinesAdded").value(0));
        exams().andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void storesTheRefreshTokenEncrypted() throws Exception {
        connect();
        ClassroomConnection saved = connectionRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(saved.getEncryptedRefreshToken()).isNotBlank().doesNotContain("refresh-secret");
    }

    @Test
    void revokedAccessAsksForAReconnectWithoutLoggingTheStudentOut() throws Exception {
        connect();
        when(google.refreshAccessToken(anyString())).thenThrow(ClassroomException.needsReconnect());

        sync().andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CLASSROOM_NEEDS_RECONNECT"));
        send(get("/api/classroom/status"), null).andExpect(jsonPath("$.status").value("NEEDS_RECONNECT"));

        connect();
        send(get("/api/classroom/status"), null).andExpect(jsonPath("$.status").value("CONNECTED"));
    }

    @Test
    void aGoogleOutageKeepsTheConnection() throws Exception {
        connect();
        when(google.listActiveCourses("access")).thenThrow(ClassroomException.googleUnavailable());

        sync().andExpect(status().isBadGateway());
        send(get("/api/classroom/status"), null).andExpect(jsonPath("$.status").value("CONNECTED"));
    }

    @Test
    void aCourseWithRestrictedCourseworkIsStillAdded() throws Exception {
        connect();
        googleHas("g1", "Physics");
        when(google.listCourseWork("access", "g1")).thenThrow(ClassroomException.googleRefused());

        sync().andExpect(status().isOk()).andExpect(jsonPath("$.coursesAdded").value(1))
            .andExpect(jsonPath("$.coursesWithoutAccess").value(1));
    }

    @Test
    void refusesAStateThatBelongsToAnotherStudent() throws Exception {
        callback(oauthState.issue(newStudent().getId())).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("CLASSROOM_CONNECT_FAILED"));
        verify(google, never()).exchangeCode(any());
    }

    @Test
    void refusesAndRevokesAPartialConsent() throws Exception {
        when(google.exchangeCode("code")).thenReturn(new Tokens("access", "refresh-secret", ALL_SCOPES.split(" ")[0]));

        callback(oauthState.issue(user.getId())).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("both")));

        verify(google).revoke("access");
        assertThat(connectionRepository.findByUserId(user.getId())).isEmpty();
    }

    @Test
    void connectReturnsTheConsentPage() throws Exception {
        when(google.consentUrl(anyString())).thenReturn("https://accounts.google.com/consent");
        send(post("/api/classroom/connect"), null).andExpect(jsonPath("$.url").value("https://accounts.google.com/consent"));
    }

    @Test
    void everythingRequiresSigningIn() throws Exception {
        mvc.perform(get("/api/classroom/status")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/classroom/connect")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/classroom")).andExpect(status().isUnauthorized());
    }
}
