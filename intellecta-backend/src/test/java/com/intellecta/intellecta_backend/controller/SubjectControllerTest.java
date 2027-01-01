package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.SubjectResponse;
import com.intellecta.intellecta_backend.service.SubjectService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SubjectControllerTest extends ControllerTestSupport {

    @Mock private SubjectService subjectService;
    @InjectMocks private SubjectController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void createReturnsTheSavedSubject() throws Exception {
        when(subjectService.createSubject(eq(1L), argThat(r -> r != null && "Physics".equals(r.getName()))))
            .thenReturn(SubjectResponse.builder().id(5L).name("Physics").semester("Semester 1").build());

        mvc.perform(post("/api/subjects/user/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Physics\",\"semester\":\"Semester 1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.name").value("Physics"));
    }

    @Test
    void createRejectsMissingFieldsAndNamesThem() throws Exception {
        mvc.perform(post("/api/subjects/user/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.name").exists())
            .andExpect(jsonPath("$.fields.semester").exists());

        verifyNoInteractions(subjectService);
    }

    @Test
    void listReturnsSubjects() throws Exception {
        when(subjectService.getAllSubjects(1L))
            .thenReturn(List.of(SubjectResponse.builder().id(5L).name("Physics").build()));

        mvc.perform(get("/api/subjects/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Physics"));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/subjects/user/1/5")).andExpect(status().isNoContent());

        verify(subjectService).deleteSubject(1L, 5L);
    }

    @Test
    void anotherStudentsSubjectsAreRefused() throws Exception {
        mvc.perform(get("/api/subjects/user/2")).andExpect(status().isUnauthorized());

        verifyNoInteractions(subjectService);
    }
}
