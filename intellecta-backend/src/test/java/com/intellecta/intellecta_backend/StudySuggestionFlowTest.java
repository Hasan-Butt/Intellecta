package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.enums.TopicStatus;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import static com.intellecta.intellecta_backend.enums.TopicStatus.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudySuggestionFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private TopicRepository topicRepository;
    @Autowired private ExamRepository examRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private Clock clock;

    private User user;
    private Subject algebra;
    private Subject physics;
    private LocalDate today;

    @BeforeEach
    void createStudent() {
        user = newStudent();
        algebra = subject("Algebra");
        physics = subject("Physics");
        today = LocalDate.now(clock);
    }

    private User newStudent() {
        return userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private Subject subject(String name) {
        return subjectRepository.save(Subject.builder().name(name).user(user).build());
    }

    private Exam exam(Subject subject, String name, int inDays) {
        return examRepository.save(Exam.builder().name(name).examDate(today.plusDays(inDays)).subject(subject).build());
    }

    private void topic(Subject subject, String title, TopicStatus status, Exam exam) {
        topicRepository.save(Topic.builder().title(title).status(status).subject(subject).exam(exam).build());
    }

    /** A topic learned long enough ago for its first review to be this many days overdue. */
    private void learnedTopic(Subject subject, String title, int overdueDays) {
        Topic topic = Topic.builder().title(title).subject(subject).build();
        topic.changeStatus(REVIEWED, today.minusDays(overdueDays + 1));
        topicRepository.save(topic);
    }

    private ResultActions suggestion() throws Exception {
        return mvc.perform(get("/api/study-suggestion").header(HttpHeaders.AUTHORIZATION,
            "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT"))).andExpect(status().isOk());
    }

    private void expectReasons(String title, String... reasons) throws Exception {
        ResultActions result = suggestion().andExpect(jsonPath("$.topic.title").value(title))
            .andExpect(jsonPath("$.topic.reasons.length()").value(reasons.length));
        for (int i = 0; i < reasons.length; i++) {
            result.andExpect(jsonPath("$.topic.reasons[" + i + "]").value(reasons[i]));
        }
    }

    @Test
    void theClosestExamWins() throws Exception {
        topic(algebra, "Vectors", NOT_STARTED, exam(algebra, "Final", 20));
        topic(physics, "Optics", IN_PROGRESS, exam(physics, "Midterm", 2));

        expectReasons("Optics", "Physics Midterm is in 2 days.", "You have started this topic but not finished it.");
    }

    @Test
    void withTheSameExamTheLeastCoveredTopicWins() throws Exception {
        Exam midterm = exam(algebra, "Midterm", 1);
        topic(algebra, "Matrices", IN_PROGRESS, midterm);
        topic(algebra, "Vectors", NOT_STARTED, midterm);

        expectReasons("Vectors", "Algebra Midterm is tomorrow.", "You have not started this topic yet.");
    }

    @Test
    void aLongOverdueReviewBeatsANewTopic() throws Exception {
        topic(algebra, "Vectors", NOT_STARTED, null);
        learnedTopic(physics, "Optics", 5);

        suggestion().andExpect(jsonPath("$.topic.review").value(true));
        expectReasons("Optics", "Its review is 5 days overdue.");
    }

    @Test
    void aNewTopicBeatsAReviewThatIsOnlyJustDue() throws Exception {
        learnedTopic(physics, "Optics", 0);
        topic(algebra, "Vectors", NOT_STARTED, null);

        suggestion().andExpect(jsonPath("$.topic.review").value(false));
        expectReasons("Vectors", "You have not started this topic yet.");
    }

    @Test
    void aGeneralTopicUsesTheNextExamOfItsSubjectOrCourse() throws Exception {
        topic(physics, "Optics", NOT_STARTED, null);
        topic(algebra, "Vectors", NOT_STARTED, null);
        exam(algebra, "Final", 30);
        courseRepository.save(Course.builder().user(user).courseName("Algebra").subject(algebra).examDate(today).build());

        expectReasons("Vectors", "Algebra exam is today.", "You have not started this topic yet.");
    }

    @Test
    void anExamThatIsOverNoLongerCounts() throws Exception {
        topic(algebra, "Vectors", NOT_STARTED, exam(algebra, "Midterm", -1));
        topic(physics, "Optics", IN_PROGRESS, exam(physics, "Final", 10));

        suggestion().andExpect(jsonPath("$.topic.title").value("Optics"));
    }

    @Test
    void saysWhyThereIsNothingToSuggest() throws Exception {
        suggestion().andExpect(jsonPath("$.topic").isEmpty())
            .andExpect(jsonPath("$.message", containsString("Add topics")));

        learnedTopic(algebra, "Vectors", -1);
        suggestion().andExpect(jsonPath("$.topic").isEmpty())
            .andExpect(jsonPath("$.message", containsString("learned every topic")));
    }

    @Test
    void otherStudentsTopicsAreNeverSuggested() throws Exception {
        topic(algebra, "Vectors", NOT_STARTED, null);
        user = newStudent();

        suggestion().andExpect(jsonPath("$.topic").isEmpty());
    }
}
