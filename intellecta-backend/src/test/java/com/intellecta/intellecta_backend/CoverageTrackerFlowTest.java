package com.intellecta.intellecta_backend;

import java.time.ZoneOffset;
import com.intellecta.intellecta_backend.config.CourseSubjectBackfill;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The coverage tracker as the browser uses it: HTTP in, database, HTTP out. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CoverageTrackerFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private CourseSubjectBackfill backfill;

    private User user;
    private final String examDate = LocalDate.now(ZoneOffset.UTC).plusDays(20).toString();

    @BeforeEach
    void createStudent() {
        String email = UUID.randomUUID() + "@example.com";
        user = userRepository.save(new User("student", email, "hashed", UserRoles.STUDENT));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        String token = jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT");
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(request);
    }

    private long idFrom(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long scheduleCourse(String name) throws Exception {
        return idFrom(send(post("/api/courses/user/" + user.getId()), """
            {"courseName":"%s","examDate":"%s","difficulty":"MEDIUM","plannedHoursPerDay":2}""".formatted(name, examDate)));
    }

    private long onlySubjectId() throws Exception {
        String body = send(get("/api/subjects/user/" + user.getId()), null)
            .andExpect(jsonPath("$.length()").value(1)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$[0].id")).longValue();
    }

    private long subjectIdOf(long courseId) {
        return courseRepository.findById(courseId).orElseThrow().getSubject().getId();
    }

    private long addTopic(long subjectId, Long examId) throws Exception {
        return idFrom(send(post("/api/topics/subject/" + subjectId),
            "{\"title\":\"Vectors\",\"status\":\"NOT_STARTED\",\"examId\":" + examId + "}"));
    }

    private long addExam(long subjectId) throws Exception {
        return idFrom(send(post("/api/exams"),
            "{\"name\":\"Midterm\",\"examDate\":\"" + examDate + "\",\"subjectId\":" + subjectId + "}"));
    }

    @Test
    void aScheduledCourseCanBeTracked() throws Exception {
        scheduleCourse("Linear Algebra");
        long subjectId = onlySubjectId();
        long examId = addExam(subjectId);
        long topicId = addTopic(subjectId, examId);

        for (String next : new String[] {"IN_PROGRESS", "REVIEWED", "MASTERED", "NOT_STARTED"}) {
            send(put("/api/topics/bulk-status"),
                "{\"updates\":[{\"id\":" + topicId + ",\"status\":\"" + next + "\"}]}").andExpect(status().isOk());
            send(get("/api/topics/subject/" + subjectId), null).andExpect(jsonPath("$[0].status").value(next));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"NOT_A_STATUS\"", "null"})
    void anInvalidStatusRejectsTheWholeSave(String badStatus) throws Exception {
        scheduleCourse("Linear Algebra");
        long subjectId = onlySubjectId();
        long first = addTopic(subjectId, null);
        long second = addTopic(subjectId, null);

        send(put("/api/topics/bulk-status"), "{\"updates\":[{\"id\":" + first + ",\"status\":\"MASTERED\"},"
            + "{\"id\":" + second + ",\"status\":" + badStatus + "}]}").andExpect(status().isBadRequest());

        send(get("/api/topics/subject/" + subjectId), null).andExpect(jsonPath("$[0].status").value("NOT_STARTED"));
    }

    @Test
    void aTopicCannotJoinAnotherSubjectsExam() throws Exception {
        long examId = addExam(subjectIdOf(scheduleCourse("Linear Algebra")));
        long otherSubject = subjectIdOf(scheduleCourse("Physics"));

        send(post("/api/topics/subject/" + otherSubject), "{\"title\":\"Vectors\",\"examId\":" + examId + "}")
            .andExpect(status().isBadRequest());
    }

    @Test
    void schedulingTheSameCourseTwiceKeepsOneSubject() throws Exception {
        scheduleCourse("Linear Algebra");
        scheduleCourse("linear algebra");

        onlySubjectId();
    }

    @Test
    void removingACourseFromTheScheduleKeepsItsTopics() throws Exception {
        long courseId = scheduleCourse("Linear Algebra");
        long subjectId = onlySubjectId();
        addTopic(subjectId, null);

        send(delete("/api/courses/user/" + user.getId() + "/" + courseId), null).andExpect(status().isNoContent());

        send(get("/api/topics/subject/" + subjectId), null).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void coursesSavedBeforeTheLinkExistedAreLinkedAtStartup() throws Exception {
        courseRepository.save(Course.builder().user(user).courseName("Old Course").build());

        backfill.run(null);

        send(get("/api/subjects/user/" + user.getId()), null).andExpect(jsonPath("$[0].name").value("Old Course"));
    }

    @Test
    void anExamWithTopicsIsNotDeletedAndSaysWhy() throws Exception {
        scheduleCourse("Linear Algebra");
        long subjectId = onlySubjectId();
        long examId = addExam(subjectId);
        addTopic(subjectId, examId);

        send(delete("/api/exams/" + examId), null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("This exam still has topics linked to it. Remove them first."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-date", "2026-13-45"})
    void aBadExamDateIsTheCallersFault(String date) throws Exception {
        scheduleCourse("Linear Algebra");

        send(post("/api/exams"),
            "{\"name\":\"Midterm\",\"examDate\":\"" + date + "\",\"subjectId\":" + onlySubjectId() + "}")
            .andExpect(status().isBadRequest());
    }

    @Test
    void anOverlongDescriptionIsRejectedBeforeTheDatabase() throws Exception {
        scheduleCourse("Linear Algebra");

        send(post("/api/topics/subject/" + onlySubjectId()),
            "{\"title\":\"Vectors\",\"description\":\"" + "d".repeat(256) + "\"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.description").exists());
    }

    @Test
    void aNonNumericSubjectIdIsTheCallersFault() throws Exception {
        send(get("/api/topics/subject/undefined"), null).andExpect(status().isBadRequest());
    }
}
