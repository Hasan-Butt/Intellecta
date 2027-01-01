package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.request.QuizSubmissionRequest;
import com.intellecta.intellecta_backend.dto.response.SubmissionDetailResponse;
import com.intellecta.intellecta_backend.model.Question;
import com.intellecta.intellecta_backend.model.Quiz;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.repository.QuizAttemptRepository;
import com.intellecta.intellecta_backend.service.QuizGradingService;
import com.intellecta.intellecta_backend.service.QuizService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class QuizControllerTest extends ControllerTestSupport {

    @Mock private QuizService quizService;
    @Mock private QuizGradingService quizGradingService;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @InjectMocks private QuizController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void listIsScopedToTheCallerWhenNoUserIsGiven() throws Exception {
        when(quizService.getAllQuizzes(1L)).thenReturn(List.of(Quiz.builder().id(2L).topic("SQL").build()));

        mvc.perform(get("/api/quizzes"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].topic").value("SQL"));
    }

    @Test
    void adminsCanListQuizzesForAStudent() throws Exception {
        AuthTestSupport.loginAsAdmin(9L);
        when(quizService.getAllQuizzes(1L)).thenReturn(List.of(Quiz.builder().id(2L).build()));

        mvc.perform(get("/api/quizzes").param("userId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(2));
    }

    @Test
    void quizzesNeverRevealTheirAnswers() throws Exception {
        Question question = Question.builder().id(4L).text("2+2?").options(List.of("3", "4"))
            .correctOptionIndex(1).modelAnswer("four").build();
        when(quizService.getQuizById(2L, 1L))
            .thenReturn(Quiz.builder().id(2L).questions(List.of(question)).attempted(false).build());

        mvc.perform(get("/api/quizzes/2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.attempted").value(false))
            .andExpect(jsonPath("$.questions[0].text").value("2+2?"))
            .andExpect(jsonPath("$.questions[0].correctOptionIndex").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.questions[0].modelAnswer").doesNotHaveJsonPath());
    }

    @Test
    void createAcceptsTheAnswerKey() throws Exception {
        when(quizService.createQuiz(argThat(q -> q != null && "SQL".equals(q.getTopic())
            && q.getQuestions().size() == 1
            && Integer.valueOf(1).equals(q.getQuestions().get(0).getCorrectOptionIndex()))))
            .thenReturn(Quiz.builder().id(2L).topic("SQL").build());

        mvc.perform(post("/api/quizzes").contentType(MediaType.APPLICATION_JSON).content("""
                {"topic":"SQL","questions":[{"text":"2+2?","options":["3","4"],"correctOptionIndex":1}]}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(2));
    }

    @Test
    void submitPassesTheAnswersToGrading() throws Exception {
        when(quizService.submitQuiz(
            new QuizSubmissionRequest(1L, 2L, Map.of(4L, 1), Map.of(5L, "Because"), 1700000000000L)))
            .thenReturn(QuizAttempt.builder().id(11L).score(1).status("PENDING_REVIEW").build());

        mvc.perform(post("/api/quizzes/submit").contentType(MediaType.APPLICATION_JSON).content("""
                {"userId":1,"quizId":2,"answers":{"4":1},"textAnswers":{"5":"Because"},"startedAt":1700000000000}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(11))
            .andExpect(jsonPath("$.score").value(1))
            .andExpect(jsonPath("$.status").value("PENDING_REVIEW"));
    }

    @Test
    void submitRejectsMissingIdsAndNamesThem() throws Exception {
        mvc.perform(post("/api/quizzes/submit").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.userId").exists())
            .andExpect(jsonPath("$.fields.quizId").exists());

        verifyNoInteractions(quizService);
    }

    @Test
    void attemptsAreReturned() throws Exception {
        when(quizService.getAttemptsByUserId(1L))
            .thenReturn(List.of(QuizAttempt.builder().id(11L).score(3).totalQuestions(5).build()));

        mvc.perform(get("/api/quizzes/attempts/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].score").value(3))
            .andExpect(jsonPath("$[0].totalQuestions").value(5));
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/quizzes?userId=2",
        "GET, /api/quizzes/2?userId=2",
        "POST, /api/quizzes/submit",
        "GET, /api/quizzes/attempts/user/2"
    })
    void actingAsAnotherStudentIsRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":2,\"quizId\":2}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(quizService);
    }

    @Test
    void ungradedSubmissionHidesTheAnswerKey() throws Exception {
        when(quizAttemptRepository.findById(11L)).thenReturn(Optional.of(attemptOf(1L)));
        when(quizGradingService.getSubmissionDetail(11L)).thenReturn(submission(false));

        mvc.perform(get("/api/quizzes/submissions/11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.graded").value(false))
            .andExpect(jsonPath("$.questions[0].correctOptionIndex").value(nullValue()))
            .andExpect(jsonPath("$.questions[0].modelAnswer").value(nullValue()))
            .andExpect(jsonPath("$.questions[0].awardedMarks").value(nullValue()))
            .andExpect(jsonPath("$.questions[0].isCorrect").value(nullValue()))
            .andExpect(jsonPath("$.questions[0].maxMarks").value(5))
            .andExpect(jsonPath("$.questions[0].studentAnswer").value("my answer"));
    }

    @Test
    void gradedSubmissionShowsTheAnswerKey() throws Exception {
        when(quizAttemptRepository.findById(11L)).thenReturn(Optional.of(attemptOf(1L)));
        when(quizGradingService.getSubmissionDetail(11L)).thenReturn(submission(true));

        mvc.perform(get("/api/quizzes/submissions/11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.questions[0].correctOptionIndex").value(1))
            .andExpect(jsonPath("$.questions[0].modelAnswer").value("model"))
            .andExpect(jsonPath("$.questions[0].awardedMarks").value(4))
            .andExpect(jsonPath("$.questions[0].isCorrect").value(true));
    }

    @Test
    void anotherStudentsSubmissionIsRefused() throws Exception {
        when(quizAttemptRepository.findById(11L)).thenReturn(Optional.of(attemptOf(2L)));

        mvc.perform(get("/api/quizzes/submissions/11")).andExpect(status().isUnauthorized());

        verifyNoInteractions(quizGradingService);
    }

    private static QuizAttempt attemptOf(long userId) {
        return QuizAttempt.builder().id(11L).user(AuthTestSupport.student(userId)).build();
    }

    private static SubmissionDetailResponse submission(boolean graded) {
        return SubmissionDetailResponse.builder().attemptId(11L).graded(graded)
            .questions(List.of(SubmissionDetailResponse.QuestionView.builder()
                .id(4L).correctOptionIndex(1).modelAnswer("model").awardedMarks(4).isCorrect(true)
                .maxMarks(5).studentAnswer("my answer").build()))
            .build();
    }
}
