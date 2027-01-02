package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.enums.TopicStatus;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static com.intellecta.intellecta_backend.enums.TopicStatus.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What the mascot knows, through HTTP and a real database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MascotFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private TopicRepository topicRepository;
    @Autowired private ExamRepository examRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private JwtUtil jwtUtil;

    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);
    private User user;
    private Subject algebra;
    private Subject physics;

    @BeforeEach
    void createStudent() {
        user = userRepository.save(new User("Sara", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
        algebra = subjectRepository.save(Subject.builder().name("Algebra").user(user).build());
        physics = subjectRepository.save(Subject.builder().name("Physics").user(user).build());
    }

    private void topic(Subject subject, TopicStatus status, Exam exam) {
        topicRepository.save(Topic.builder().title("Topic").status(status).subject(subject).exam(exam).build());
    }

    private Exam exam(Subject subject, String name, int inDays) {
        return examRepository.save(Exam.builder().name(name).examDate(today.plusDays(inDays)).subject(subject).build());
    }

    private String token() {
        return "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT");
    }

    private ResultActions facts() throws Exception {
        return mvc.perform(get("/api/mascot").header(HttpHeaders.AUTHORIZATION, token())).andExpect(status().isOk());
    }

    private ResultActions saveMode(String mode) throws Exception {
        return mvc.perform(put("/api/users/{id}/profile", user.getId()).header(HttpHeaders.AUTHORIZATION, token())
            .contentType(MediaType.APPLICATION_JSON).content("{\"mascot\":\"" + mode + "\"}"));
    }

    @Test
    void aNewStudentHasNothingToReport() throws Exception {
        facts()
            .andExpect(jsonPath("$.mode").value("on"))
            .andExpect(jsonPath("$.name").value("Sara"))
            .andExpect(jsonPath("$.streakDays").value(0))
            .andExpect(jsonPath("$.studiedToday").value(false))
            .andExpect(jsonPath("$.level").value(1))
            .andExpect(jsonPath("$.xpToNextLevel").value(282))
            .andExpect(jsonPath("$.reviewsDue").value(0))
            .andExpect(jsonPath("$.nextExam").isEmpty())
            .andExpect(jsonPath("$.weakestSubject").isEmpty());
    }

    @ParameterizedTest(name = "last studied {0} days ago")
    @CsvSource({"0, 5, true", "1, 5, false", "2, 0, false"})
    void theStreakEndsAfterAMissedDay(int daysAgo, int streak, boolean studiedToday) throws Exception {
        user.setStreakDays(5);
        user.setLastStudyDate(today.minusDays(daysAgo));
        userRepository.save(user);

        facts().andExpect(jsonPath("$.streakDays").value(streak)).andExpect(jsonPath("$.studiedToday").value(studiedToday));
    }

    @Test
    void theNextExamCountsOnlyItsOwnTopics() throws Exception {
        Exam midterm = exam(physics, "Midterm", 3);
        Exam retake = exam(physics, "Final", 40);
        topic(physics, NOT_STARTED, midterm);
        topic(physics, IN_PROGRESS, null);
        topic(physics, MASTERED, null);
        topic(physics, NOT_STARTED, retake);
        topic(algebra, NOT_STARTED, exam(algebra, "Quiz", 9));

        facts()
            .andExpect(jsonPath("$.nextExam.name").value("Physics Midterm"))
            .andExpect(jsonPath("$.nextExam.daysLeft").value(3))
            .andExpect(jsonPath("$.nextExam.topics").value(3))
            .andExpect(jsonPath("$.nextExam.topicsLeft").value(2));
    }

    @Test
    void anExamFromTheScheduleCountsToo() throws Exception {
        courseRepository.save(Course.builder().user(user).courseName("Algebra").subject(algebra).examDate(today).build());

        facts()
            .andExpect(jsonPath("$.nextExam.name").value("Algebra exam"))
            .andExpect(jsonPath("$.nextExam.daysLeft").value(0))
            .andExpect(jsonPath("$.nextExam.topics").value(0));
    }

    @Test
    void theSubjectWithTheSmallestShareLearnedIsTheWeakest() throws Exception {
        topic(algebra, MASTERED, null);
        topic(algebra, REVIEWED, null);
        topic(algebra, NOT_STARTED, null);
        topic(physics, REVIEWED, null);
        topic(physics, IN_PROGRESS, null);

        facts()
            .andExpect(jsonPath("$.weakestSubject.name").value("Physics"))
            .andExpect(jsonPath("$.weakestSubject.topics").value(2))
            .andExpect(jsonPath("$.weakestSubject.topicsLearned").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"mini", "off", "on"})
    void theChoiceIsSavedForTheUser(String mode) throws Exception {
        saveMode(mode).andExpect(status().isOk()).andExpect(jsonPath("$.mascot").value(mode));

        facts().andExpect(jsonPath("$.mode").value(mode));
    }

    @Test
    void anUnknownChoiceIsRefused() throws Exception {
        saveMode("huge").andExpect(status().isBadRequest());
    }

    @Test
    void aVisitorGetsNothing() throws Exception {
        mvc.perform(get("/api/mascot")).andExpect(status().is4xxClientError());
    }
}
