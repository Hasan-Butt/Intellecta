package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.ai.AiException;
import com.intellecta.intellecta_backend.ai.AiProvider;
import com.intellecta.intellecta_backend.ai.AiRequest;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.Notes;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.NotesRepository;
import com.intellecta.intellecta_backend.repository.PracticeQuizRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"ai.provider=fake", "ai.api-key=test-key", "ai.daily-limit=3"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PracticeQuizFlowTest {

    private static final String GOOD_QUESTION = """
        {"question":"What do plants absorb?","options":["Light","Sound","Sand","Iron"],"correctOptionIndex":0,"explanation":"The note says so."}""";

    /** Answers with JSON set by the test, in the structure the request asks for. */
    static class FakeProvider implements AiProvider {
        volatile String answer;
        volatile AiException failure;
        volatile AiRequest<?> lastRequest;

        @Override
        public String id() {
            return "fake";
        }

        @Override
        public <T> T generate(AiRequest<T> request) {
            lastRequest = request;
            if (failure != null) throw failure;
            try {
                return new ObjectMapper().readValue(answer, request.answerType());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        FakeProvider fakeProvider() {
            return new FakeProvider();
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private NotesRepository notesRepository;
    @Autowired private PracticeQuizRepository practiceQuizRepository;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private FakeProvider ai;

    private User sara;
    private Long noteId;

    @BeforeEach
    void createStudentWithNote() {
        sara = newStudent();
        noteId = note("<p>Photosynthesis &amp; light</p><img src=\"data:image/png;base64,AAAA\"><p>"
            + "Plants absorb light and turn it into sugar. ".repeat(4) + "</p>");
        ai.failure = null;
        ai.answer = "{\"questions\":[" + GOOD_QUESTION + "]}";
    }

    private User newStudent() {
        return userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private Long note(String content) {
        return notesRepository.save(Notes.builder().title("Plants").content(content).user(sara).build()).getId();
    }

    private ResultActions send(User user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.AUTHORIZATION,
            "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT")));
    }

    private ResultActions draft(User user, Long noteId, int count) throws Exception {
        return send(user, post("/api/practice-quizzes/draft")
            .content("{\"noteId\":" + noteId + ",\"questionCount\":" + count + "}"));
    }

    private ResultActions save(String title, String options, int correct) throws Exception {
        return send(sara, post("/api/practice-quizzes").content("""
            {"title":"%s","questions":[{"text":"Q1","options":%s,"correctOptionIndex":%d,"explanation":null}]}
            """.formatted(title, options, correct)));
    }

    private void expectRemaining(int remaining) throws Exception {
        send(sara, get("/api/ai/status")).andExpect(jsonPath("$.available").value(true))
            .andExpect(jsonPath("$.remainingToday").value(remaining));
    }

    @Test
    void aDraftIsNotSavedUntilTheStudentSavesIt() throws Exception {
        draft(sara, noteId, 5).andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Plants"))
            .andExpect(jsonPath("$.questions[0].text").value("What do plants absorb?"));
        send(sara, get("/api/practice-quizzes")).andExpect(jsonPath("$.length()").value(0));

        save("My plants quiz", "[\"B\",\"A\"]", 1).andExpect(status().isCreated());

        send(sara, get("/api/practice-quizzes")).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].title").value("My plants quiz"))
            .andExpect(jsonPath("$[0].questionCount").value(1));
        Long id = practiceQuizRepository.findSummaries(sara.getId()).get(0).id();
        send(sara, get("/api/practice-quizzes/" + id))
            .andExpect(jsonPath("$.questions[0].options[0]").value("B"))
            .andExpect(jsonPath("$.questions[0].correctOptionIndex").value(1));
        send(sara, delete("/api/practice-quizzes/" + id)).andExpect(status().isNoContent());
        send(sara, get("/api/practice-quizzes")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void onlyTheNotesTextIsSentToTheAi() throws Exception {
        draft(sara, noteId, 5);

        assertThat(ai.lastRequest.material()).contains("Photosynthesis & light\n", "Plants absorb light")
            .doesNotContain("base64", "<p>", sara.getEmail());
    }

    @Test
    void unusableQuestionsAreDropped() throws Exception {
        ai.answer = "{\"questions\":["
            + "{\"question\":\"No such answer\",\"options\":[\"A\",\"B\"],\"correctOptionIndex\":2,\"explanation\":\"\"},"
            + "{\"question\":\"One option\",\"options\":[\"A\"],\"correctOptionIndex\":0,\"explanation\":\"\"},"
            + GOOD_QUESTION + "," + GOOD_QUESTION + "]}";

        draft(sara, noteId, 1).andExpect(jsonPath("$.questions.length()").value(1))
            .andExpect(jsonPath("$.questions[0].text").value("What do plants absorb?"));

        ai.answer = "{\"questions\":[]}";
        draft(sara, noteId, 1).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void theDailyLimitIsPerStudent() throws Exception {
        for (int i = 0; i < 3; i++) draft(sara, noteId, 1).andExpect(status().isOk());

        draft(sara, noteId, 1).andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.message", containsString("all 3 AI requests")));
        expectRemaining(0);
        sara = newStudent();
        expectRemaining(3);
    }

    @Test
    void parallelRequestsCannotPassTheLimit() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            Callable<Integer> request = () -> draft(sara, noteId, 1).andReturn().getResponse().getStatus();
            List<Integer> statuses = new java.util.ArrayList<>();
            for (Future<Integer> result : pool.invokeAll(java.util.Collections.nCopies(8, request))) statuses.add(result.get());

            assertThat(statuses).containsOnly(200, 429);
            assertThat(statuses.stream().filter(code -> code == 200)).hasSize(3);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void anUnreachableServiceDoesNotUseUpTheLimit() throws Exception {
        ai.failure = AiException.unavailable();
        draft(sara, noteId, 1).andExpect(status().isBadGateway());
        expectRemaining(3);

        ai.failure = AiException.noAnswer();
        draft(sara, noteId, 1).andExpect(status().isUnprocessableEntity());
        expectRemaining(2);
    }

    @Test
    void notesOfTheWrongLengthAreRefusedWithoutUsingTheLimit() throws Exception {
        draft(sara, note("<b>Short</b>"), 1).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("too short")));
        draft(sara, note("word ".repeat(10_000)), 1).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("too long")));
        draft(sara, noteId, 11).andExpect(status().isBadRequest());
        expectRemaining(3);
    }

    @Test
    void invalidQuizzesAreNotSaved() throws Exception {
        save(" ", "[\"A\",\"B\"]", 0).andExpect(status().isBadRequest());
        save("Quiz", "[\"A\"]", 0).andExpect(status().isBadRequest());
        save("Quiz", "[\"A\",\" \"]", 0).andExpect(status().isBadRequest());
        save("Quiz", "[\"A\",\"B\"]", 2).andExpect(status().isBadRequest());
        send(sara, get("/api/practice-quizzes")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void otherStudentsCannotReachTheQuizOrTheNote() throws Exception {
        save("Private", "[\"A\",\"B\"]", 0);
        Long id = practiceQuizRepository.findSummaries(sara.getId()).get(0).id();
        User omar = newStudent();

        ai.lastRequest = null;
        assertThat(draft(omar, noteId, 1).andReturn().getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(ai.lastRequest).isNull();
        assertThat(send(omar, get("/api/practice-quizzes/" + id)).andReturn().getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(send(omar, delete("/api/practice-quizzes/" + id)).andReturn().getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(practiceQuizRepository.existsById(id)).isTrue();
    }
}
