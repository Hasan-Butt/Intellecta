package com.intellecta.intellecta_backend;

import java.time.ZoneOffset;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.*;
import com.intellecta.intellecta_backend.repository.*;
import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Two equal courses and 4 hours a day, so a plan gives each course 2 hours a day. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RescheduleFlowTest {

    private static final String PHYSICS_HOURS = "$.blocks[?(@.courseName=='Physics')].hoursAllocated";
    private static final String HISTORY_HOURS = "$.blocks[?(@.courseName=='History')].hoursAllocated";

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private StudyPlanRepository studyPlanRepository;
    @Autowired private StudySessionRepository studySessionRepository;
    @Autowired private JwtUtil jwtUtil;

    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);
    private User sara;
    private Course physics;
    private Course history;

    @BeforeEach
    void createStudentWithTwoCourses() {
        sara = userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
        physics = addCourse("Physics");
        history = addCourse("History");
    }

    private Course addCourse(String name) {
        return courseRepository.save(Course.builder().user(sara).courseName(name).examDate(today.plusDays(40)).build());
    }

    private void planStarted(int daysAgo) {
        StudyPlan plan = StudyPlan.builder().userId(sara.getId()).startDate(today.minusDays(daysAgo)).hoursPerDay(4)
            .blocks(new ArrayList<>()).build();
        for (int i = 0; i < 7; i++) {
            LocalDate date = plan.getStartDate().plusDays(i);
            plan.getBlocks().add(new StudyPlanBlock(physics.getId(), date, 120));
            plan.getBlocks().add(new StudyPlanBlock(history.getId(), date, 120));
        }
        studyPlanRepository.save(plan);
    }

    private void studied(String subject, int daysAgo, int minutes) {
        var start = today.minusDays(daysAgo).atTime(9, 0);
        studySessionRepository.save(StudySession.builder().user(sara).subject(subject)
            .startTime(start).endTime(start.plusMinutes(minutes)).build());
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION,
            "Bearer " + jwtUtil.generateToken(sara.getEmail(), sara.getId(), "STUDENT")));
    }

    private ResultActions getPlan() throws Exception {
        return send(get("/api/schedule/user/" + sara.getId()));
    }

    private ResultActions plan(String action, double hours) throws Exception {
        return send(post("/api/schedule/user/" + sara.getId() + action)
            .contentType(MediaType.APPLICATION_JSON).content("{\"availableHoursPerDay\":" + hours + "}"));
    }

    @Test
    void aGeneratedPlanIsStillThereLaterAndGeneratingAgainReplacesIt() throws Exception {
        getPlan().andExpect(status().isNoContent());

        plan("/generate", 4).andExpect(status().isOk());
        plan("/generate", 6).andExpect(status().isOk());

        getPlan().andExpect(status().isOk())
            .andExpect(jsonPath("$.availableHoursPerDay").value(6))
            .andExpect(jsonPath("$.blocks.length()").value(14))
            .andExpect(jsonPath(PHYSICS_HOURS, everyItem(is(3.0))))
            .andExpect(jsonPath("$.behind").isEmpty());
    }

    @Test
    void missedStudyTimeIsWhatFocusSessionsDidNotCover() throws Exception {
        planStarted(2);
        studied("physics", 2, 60);
        studied("History", 1, 240);

        // Physics: 4 hours planned, 1 studied. History made up for the first day on the second.
        getPlan().andExpect(jsonPath("$.behind.length()").value(1))
            .andExpect(jsonPath("$.behind[0].courseName").value("Physics"))
            .andExpect(jsonPath("$.behind[0].missedHours").value(3.0))
            .andExpect(jsonPath("$.catchUpHoursPerDay").value(4.5));
    }

    @Test
    void todaysPlanIsNotMissedYetAndOnlyExtraTimeTodayCountsForEarlierDays() throws Exception {
        planStarted(1);
        studied("History", 1, 120);
        studied("Physics", 0, 180);

        // Today's 3 hours cover today's 2, and 1 of the 2 missed yesterday.
        getPlan().andExpect(jsonPath("$.behind.length()").value(1))
            .andExpect(jsonPath("$.behind[0].missedHours").value(1.0));
    }

    @Test
    void aFewMissedMinutesAreIgnored() throws Exception {
        planStarted(1);
        studied("Physics", 1, 110);
        studied("History", 1, 105);

        getPlan().andExpect(jsonPath("$.behind").isEmpty());
        plan("/reschedule", 4).andExpect(status().isBadRequest());
    }

    @Test
    void reschedulingWithTheSameHoursGivesTheMissedCourseMoreOfThem() throws Exception {
        planStarted(2);
        studied("History", 2, 240);

        // Physics missed 4 hours: 34 minutes a day come first, and the rest of the day is shared as before.
        plan("/reschedule", 4).andExpect(status().isOk())
            .andExpect(jsonPath("$.blocks.length()").value(14))
            .andExpect(jsonPath("$.blocks[0].date").value(today.toString()))
            .andExpect(jsonPath(PHYSICS_HOURS, everyItem(closeTo(2.3, 0.05))))
            .andExpect(jsonPath(HISTORY_HOURS, everyItem(closeTo(1.7, 0.05))))
            .andExpect(jsonPath("$.unplannedHours").value(0.0));

        getPlan().andExpect(jsonPath("$.behind").isEmpty());
    }

    @Test
    void reschedulingWithMoreHoursTakesNothingFromOtherCourses() throws Exception {
        planStarted(2);
        studied("History", 2, 240);

        plan("/reschedule", 4.6).andExpect(status().isOk())
            .andExpect(jsonPath(PHYSICS_HOURS, everyItem(closeTo(2.6, 0.05))))
            .andExpect(jsonPath(HISTORY_HOURS, everyItem(closeTo(2.0, 0.05))));
    }

    @Test
    void saysHowMuchDoesNotFitBeforeTheExam() throws Exception {
        planStarted(6);
        studied("History", 6, 720);
        physics.setExamDate(today.plusDays(1));
        courseRepository.save(physics);

        // 12 hours missed and two days left, of which catching up may take half: 2 hours each.
        plan("/reschedule", 4).andExpect(jsonPath("$.unplannedHours").value(8.0));
    }

    @Test
    void coursesWhoseExamIsOverOrThatWereDeletedAreNotMissed() throws Exception {
        planStarted(3);
        physics.setExamDate(today.minusDays(1));
        courseRepository.save(physics);
        courseRepository.delete(history);

        getPlan().andExpect(status().isOk())
            .andExpect(jsonPath("$.behind").isEmpty())
            .andExpect(jsonPath(HISTORY_HOURS).isEmpty());
    }

    @Test
    void anEndedPlanShowsNoBlocksAndIsForgottenAfterAWeek() throws Exception {
        planStarted(8);
        getPlan().andExpect(jsonPath("$.blocks").isEmpty()).andExpect(jsonPath("$.behind.length()").value(2));

        StudyPlan plan = studyPlanRepository.findByUserId(sara.getId()).orElseThrow();
        plan.setStartDate(today.minusDays(15));
        studyPlanRepository.save(plan);
        getPlan().andExpect(status().isNoContent());
    }

    @Test
    void otherStudentsCannotSeeOrChangeThePlan() throws Exception {
        long other = sara.getId() + 1;

        send(get("/api/schedule/user/" + other)).andExpect(status().isUnauthorized());
        send(post("/api/schedule/user/" + other + "/reschedule")
            .contentType(MediaType.APPLICATION_JSON).content("{\"availableHoursPerDay\":4}"))
            .andExpect(status().isUnauthorized());
    }
}
