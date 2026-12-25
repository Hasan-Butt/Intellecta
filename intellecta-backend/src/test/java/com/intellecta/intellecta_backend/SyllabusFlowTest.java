package com.intellecta.intellecta_backend;

import java.time.ZoneOffset;
import com.intellecta.intellecta_backend.ai.FakeAiProvider;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.service.SyllabusService;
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

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"ai.provider=fake", "ai.api-key=test-key", "ai.daily-limit=3"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SyllabusFlowTest {

    private static final byte[] PDF = "%PDF-1.7 outline".getBytes();

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private TopicRepository topicRepository;
    @Autowired private ExamRepository examRepository;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private FakeAiProvider ai;

    private User sara;
    private Subject physics;

    @BeforeEach
    void createStudentWithSubject() {
        sara = newStudent();
        physics = subjectRepository.save(Subject.builder().name("Physics").user(sara).build());
        ai.reset("""
            {"topics":[{"title":" Optics ","description":"Lenses"},{"title":"Waves","description":""},
                       {"title":"optics","description":"again"},{"title":" ","description":"no name"}]}""");
    }

    private User newStudent() {
        return userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private ResultActions send(User user, String action, MediaType type, byte[] body) throws Exception {
        return mvc.perform(post("/api/topics/subject/" + physics.getId() + action).contentType(type).content(body)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT")));
    }

    private ResultActions suggest(User user, byte[] pdf) throws Exception {
        return send(user, "/suggestions", MediaType.APPLICATION_PDF, pdf);
    }

    private ResultActions confirm(User user, String json) throws Exception {
        return send(user, "/bulk", MediaType.APPLICATION_JSON, json.getBytes());
    }

    private List<Topic> topics() {
        return topicRepository.findBySubjectIdOrderByIdAsc(physics.getId());
    }

    @Test
    void suggestsEachTopicOnceAndSavesNothing() throws Exception {
        suggest(sara, PDF).andExpect(status().isOk())
            .andExpect(jsonPath("$.topics.length()").value(2))
            .andExpect(jsonPath("$.topics[0].title").value("Optics"))
            .andExpect(jsonPath("$.topics[0].description").value("Lenses"))
            .andExpect(jsonPath("$.topics[1].title").value("Waves"))
            .andExpect(jsonPath("$.alreadyTracked").value(0));

        assertThat(ai.lastRequest.pdf()).isEqualTo(PDF);
        assertThat(topics()).isEmpty();
    }

    @Test
    void leavesOutTopicsTheSubjectAlreadyHas() throws Exception {
        topicRepository.save(Topic.builder().title("OPTICS").subject(physics).build());

        suggest(sara, PDF).andExpect(jsonPath("$.topics.length()").value(1))
            .andExpect(jsonPath("$.topics[0].title").value("Waves"))
            .andExpect(jsonPath("$.alreadyTracked").value(1));
    }

    @Test
    void tooLongAnswersAreShortenedToWhatTheTrackerCanStore() throws Exception {
        ai.reset("{\"topics\":[{\"title\":\"" + "t".repeat(300) + "\",\"description\":\"" + "d".repeat(300) + "\"}]}");

        suggest(sara, PDF).andExpect(jsonPath("$.topics[0].title").value("t".repeat(199) + "…"))
            .andExpect(jsonPath("$.topics[0].description").value("d".repeat(254) + "…"));
    }

    @Test
    void aDocumentWithoutTopicsIsReported() throws Exception {
        ai.reset("{\"topics\":[]}");

        suggest(sara, PDF).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void onlyPdfsOfAReasonableSizeReachTheAi() throws Exception {
        suggest(sara, "PK not a pdf".getBytes()).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("as a PDF")));
        suggest(sara, new byte[0]).andExpect(status().isBadRequest());
        suggest(sara, Arrays.copyOf(PDF, SyllabusService.MAX_PDF_BYTES + 1)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("10 MB")));

        assertThat(ai.lastRequest).isNull();
    }

    @Test
    void confirmedTopicsGoIntoTheTrackerInOrder() throws Exception {
        Exam exam = examRepository.save(Exam.builder().name("Final").examDate(LocalDate.now(ZoneOffset.UTC).plusDays(9)).subject(physics).build());

        confirm(sara, """
            {"examId":%d,"topics":[{"title":"Waves","description":null},{"title":"Optics","description":"Lenses"}]}
            """.formatted(exam.getId())).andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("NOT_STARTED"));

        assertThat(topics()).extracting(Topic::getTitle).containsExactly("Waves", "Optics");
        assertThat(topics()).allSatisfy(topic -> assertThat(topic.getExam().getId()).isEqualTo(exam.getId()));
    }

    @Test
    void invalidTopicsAreAllRefused() throws Exception {
        confirm(sara, "{\"topics\":[]}").andExpect(status().isBadRequest());
        confirm(sara, "{\"topics\":[{\"title\":\"Waves\"},{\"title\":\" \"}]}").andExpect(status().isBadRequest());
        confirm(sara, "{\"examId\":999999,\"topics\":[{\"title\":\"Waves\"}]}").andExpect(status().isBadRequest());

        assertThat(topics()).isEmpty();
    }

    @Test
    void otherStudentsCannotUseTheSubject() throws Exception {
        User omar = newStudent();

        suggest(omar, PDF).andExpect(status().isUnauthorized());
        confirm(omar, "{\"topics\":[{\"title\":\"Waves\"}]}").andExpect(status().isUnauthorized());

        assertThat(ai.lastRequest).isNull();
        assertThat(topics()).isEmpty();
    }
}
