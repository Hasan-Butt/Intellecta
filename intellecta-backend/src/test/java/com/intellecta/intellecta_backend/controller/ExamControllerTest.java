package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.ExamResponse;
import com.intellecta.intellecta_backend.service.ExamService;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ExamControllerTest extends ControllerTestSupport {

    @Mock private ExamService examService;
    @InjectMocks private ExamController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
    }

    @Test
    void createReturnsTheSavedExam() throws Exception {
        when(examService.createExam(argThat(r -> r != null && "Midterm".equals(r.getName())
            && "2027-01-20".equals(r.getExamDate()) && Long.valueOf(5L).equals(r.getSubjectId()))))
            .thenReturn(ExamResponse.builder().id(4L).name("Midterm").subjectId(5L).daysLeft(27).build());

        mvc.perform(post("/api/exams").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Midterm\",\"examDate\":\"2027-01-20\",\"subjectId\":5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(4))
            .andExpect(jsonPath("$.subjectId").value(5))
            .andExpect(jsonPath("$.daysLeft").value(27));
    }

    @Test
    void createRejectsMissingFieldsAndNamesThem() throws Exception {
        mvc.perform(post("/api/exams").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.name").exists())
            .andExpect(jsonPath("$.fields.examDate").exists())
            .andExpect(jsonPath("$.fields.subjectId").exists());

        verifyNoInteractions(examService);
    }

    @Test
    void listReturnsTheSubjectsExams() throws Exception {
        when(examService.getExamsBySubject(5L))
            .thenReturn(List.of(ExamResponse.builder().name("Midterm").subjectName("Physics").build()));

        mvc.perform(get("/api/exams/subject/5"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Midterm"))
            .andExpect(jsonPath("$[0].subjectName").value("Physics"));
    }

    @Test
    void dateIsUpdated() throws Exception {
        when(examService.updateExamDate(4L, "2027-02-01"))
            .thenReturn(ExamResponse.builder().id(4L).examDate("2027-02-01").build());

        mvc.perform(put("/api/exams/4/date").contentType(MediaType.APPLICATION_JSON)
                .content("{\"examDate\":\"2027-02-01\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.examDate").value("2027-02-01"));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/exams/4")).andExpect(status().isNoContent());

        verify(examService).deleteExam(4L);
    }
}
