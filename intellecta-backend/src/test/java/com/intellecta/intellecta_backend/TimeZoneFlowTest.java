package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.support.TestClock;
import com.intellecta.intellecta_backend.model.DistractionEntry;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.repository.DistractionRepository;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import com.jayway.jsonpath.JsonPath;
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

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The time bug end to end: a student who studies across midnight, on a Sunday that becomes a Monday,
 * while it is still Sunday evening in UTC.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TimeZoneFlowTest {

    /** Sunday 23:50 in Karachi. */
    private static final LocalDateTime BEFORE_MIDNIGHT = LocalDateTime.of(2026, 3, 8, 18, 50);
    /** Monday 00:20 in Karachi. */
    private static final LocalDateTime AFTER_MIDNIGHT = LocalDateTime.of(2026, 3, 8, 19, 20);

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private StudySessionRepository sessionRepository;
    @Autowired private DistractionRepository distractionRepository;
    @Autowired private JwtUtil jwtUtil;
    @MockitoBean private Clock clock;

    private void now(LocalDateTime utc) {
        TestClock.set(clock, utc);
    }

    private User studentIn(String timeZone) throws Exception {
        User user = userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
        as(user, put("/api/users/" + user.getId() + "/profile"), "{\"timeZone\":\"" + timeZone + "\"}").andExpect(status().isOk());
        return userRepository.findById(user.getId()).orElseThrow();
    }

    private ResultActions as(User user, MockHttpServletRequestBuilder request, String json) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT"));
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(request);
    }

    private void studyAcrossMidnight(User user) throws Exception {
        now(BEFORE_MIDNIGHT);
        String session = as(user, post("/api/sessions/user/" + user.getId() + "/start"), "{\"subject\":\"Physics\"}")
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        now(AFTER_MIDNIGHT);
        as(user, patch("/api/sessions/" + JsonPath.read(session, "$.id") + "/end"), "{\"pomodorosCompleted\":1}")
            .andExpect(status().isOk());
        distractionRepository.save(DistractionEntry.builder().user(user).reason("Phone").loggedAt(AFTER_MIDNIGHT.minusMinutes(10)).build());
    }

    private ResultActions dashboard(User user) throws Exception {
        return as(user, get("/api/dashboard/user/" + user.getId()), null).andExpect(status().isOk());
    }

    @Test
    void timesAreSentWithTheirOffset() throws Exception {
        User sara = studentIn("Asia/Karachi");
        studyAcrossMidnight(sara);

        as(sara, get("/api/sessions/user/" + sara.getId()), null)
            .andExpect(jsonPath("$[0].startTime").value("2026-03-08T18:50:00Z"))
            .andExpect(jsonPath("$[0].endTime").value("2026-03-08T19:20:00Z"))
            .andExpect(jsonPath("$[0].durationMinutes").value(30));
        as(sara, get("/api/distractions/user/" + sara.getId() + "/logs"), null)
            .andExpect(jsonPath("$[0].loggedAt").value("2026-03-08T19:10:00Z"));
        as(sara, post("/api/distractions/user/" + sara.getId()), "{\"reason\":\"Phone\"}")
            .andExpect(jsonPath("$.loggedAt").value(matchesPattern("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d(\\.\\d+)?Z")));
    }

    @Test
    void theWeekChangesAtTheStudentsMidnight() throws Exception {
        User sara = studentIn("Asia/Karachi");
        studyAcrossMidnight(sara);

        dashboard(sara)
            .andExpect(jsonPath("$.focusWeek[*].dayLabel", contains("Tue", "Wed", "Thu", "Fri", "Sat", "Sun", "Mon")))
            .andExpect(jsonPath("$.focusWeek[*].focusMinutes", contains(0, 0, 0, 0, 0, 30, 0)))
            .andExpect(jsonPath("$.focusWeek[*].hadDistraction", contains(false, false, false, false, false, false, true)))
            .andExpect(jsonPath("$.distractionSummary.dailyCounts", contains(0, 0, 0, 0, 0, 0, 1)));
        assertThat(userRepository.findById(sara.getId()).orElseThrow().getLastStudyDate()).isEqualTo(LocalDate.of(2026, 3, 9));
    }

    @Test
    void theSameMomentsAreAnotherDayForAStudentElsewhere() throws Exception {
        User bob = studentIn("America/New_York");
        studyAcrossMidnight(bob);

        dashboard(bob)
            .andExpect(jsonPath("$.focusWeek[6].dayLabel").value("Sun"))
            .andExpect(jsonPath("$.focusWeek[*].focusMinutes", contains(0, 0, 0, 0, 0, 0, 30)))
            .andExpect(jsonPath("$.distractionSummary.dailyCounts", contains(0, 0, 0, 0, 0, 0, 1)));
        assertThat(userRepository.findById(bob.getId()).orElseThrow().getLastStudyDate()).isEqualTo(LocalDate.of(2026, 3, 8));
    }

    @Test
    void theComparisonHeatmapUsesEachStudentsOwnDays() throws Exception {
        User sara = studentIn("Asia/Karachi");
        User bob = studentIn("America/New_York");
        for (User user : List.of(sara, bob)) {
            sessionRepository.save(StudySession.builder().user(user).subject("Physics")
                .startTime(BEFORE_MIDNIGHT).endTime(BEFORE_MIDNIGHT.plusHours(2)).build());
        }
        now(AFTER_MIDNIGHT);

        as(sara, get("/api/leaderboards/compare/" + sara.getId() + "/" + bob.getId()), null)
            .andExpect(jsonPath("$.me.heatmap", contains(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 4, 0)))
            .andExpect(jsonPath("$.peer.heatmap", contains(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 4)));
    }

    @Test
    void sessionsFromBeforeTheFixKeepTheirClockTimeAndDay() throws Exception {
        User sara = studentIn("Asia/Karachi");
        LocalDateTime sundayNight = LocalDateTime.of(2026, 3, 8, 23, 30);
        sessionRepository.save(StudySession.builder().user(sara).subject("Physics")
            .legacyStartTime(sundayNight).legacyEndTime(sundayNight.plusMinutes(25)).build());
        now(AFTER_MIDNIGHT);

        as(sara, get("/api/sessions/user/" + sara.getId()), null)
            .andExpect(jsonPath("$[0].startTime").value("2026-03-08T18:30:00Z"))
            .andExpect(jsonPath("$[0].durationMinutes").value(25));
        dashboard(sara).andExpect(jsonPath("$.focusWeek[*].focusMinutes", contains(0, 0, 0, 0, 0, 25, 0)));
    }

    @Test
    void anUnknownTimeZoneIsRefused() throws Exception {
        User sara = studentIn("Asia/Karachi");

        as(sara, put("/api/users/" + sara.getId() + "/profile"), "{\"timeZone\":\"Mars/Base\"}").andExpect(status().isBadRequest());

        assertThat(userRepository.findById(sara.getId()).orElseThrow().getTimeZone()).isEqualTo("Asia/Karachi");
    }
}
