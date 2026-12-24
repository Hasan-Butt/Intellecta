package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.SubmissionDetailResponse;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.service.QuizGradingService;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class QuizSubmissionControllerTest extends ControllerTestSupport {

    @Mock private QuizGradingService quizGradingService;
    @InjectMocks private QuizSubmissionController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
    }

    @Test
    void pendingSubmissionsAreListed() throws Exception {
        when(quizGradingService.getPendingSubmissions())
            .thenReturn(List.of(QuizAttempt.builder().id(11L).status("PENDING_REVIEW").build()));

        mvc.perform(get("/api/admin/quiz-submissions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(11))
            .andExpect(jsonPath("$[0].status").value("PENDING_REVIEW"));
    }

    @Test
    void gradersSeeTheAnswerKeyBeforeGrading() throws Exception {
        when(quizGradingService.getSubmissionDetail(11L)).thenReturn(SubmissionDetailResponse.builder()
            .attemptId(11L).graded(false)
            .questions(List.of(SubmissionDetailResponse.QuestionView.builder().modelAnswer("model").build()))
            .build());

        mvc.perform(get("/api/admin/quiz-submissions/11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.attemptId").value(11))
            .andExpect(jsonPath("$.questions[0].modelAnswer").value("model"));
    }

    @Test
    void gradingUsesTheAttemptInThePathAndTheMarksPerQuestion() throws Exception {
        when(quizGradingService.gradeSubmission(11L, Map.of(4L, 5, 6L, 2)))
            .thenReturn(QuizAttempt.builder().id(11L).graded(true).totalMarks(7).build());

        mvc.perform(post("/api/admin/quiz-submissions/11/grade").contentType(MediaType.APPLICATION_JSON)
                .content("{\"attemptId\":99,\"questionMarks\":{\"4\":5,\"6\":2}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.graded").value(true))
            .andExpect(jsonPath("$.totalMarks").value(7));
    }
}
