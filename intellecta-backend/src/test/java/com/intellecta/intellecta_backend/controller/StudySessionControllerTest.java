package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.BadgeDefinitionResponse;
import com.intellecta.intellecta_backend.dto.response.StudySessionResponse;
import com.intellecta.intellecta_backend.service.StudySessionService;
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

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudySessionControllerTest extends ControllerTestSupport {

    @Mock private StudySessionService sessionService;
    @InjectMocks private StudySessionController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    /** Browser tabs opened before the time zone fix still send a time without a zone. It must be ignored, not refused. */
    @Test
    void startReturnsTheNewSession() throws Exception {
        when(sessionService.startSession(eq(1L), argThat(r -> r != null && "Physics".equals(r.getSubject()) && r.isDeepWork())))
            .thenReturn(StudySessionResponse.builder().id(12L).subject("Physics").deepWork(true).build());

        mvc.perform(post("/api/sessions/user/1/start").contentType(MediaType.APPLICATION_JSON)
                .content("{\"subject\":\"Physics\",\"startTime\":\"2026-05-01T09:00:00\",\"deepWork\":true}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(12))
            .andExpect(jsonPath("$.deepWork").value(true));
    }

    @Test
    void endReportsNewlyEarnedBadges() throws Exception {
        when(sessionService.endSession(eq(12L), argThat(r -> r != null && r.getPomodorosCompleted() == 3)))
            .thenReturn(StudySessionResponse.builder().id(12L).pomodorosCompleted(3)
                .newBadges(List.of(BadgeDefinitionResponse.builder().badgeKey("MARATHON").build())).build());

        mvc.perform(patch("/api/sessions/12/end").contentType(MediaType.APPLICATION_JSON)
                .content("{\"pomodorosCompleted\":3}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.pomodorosCompleted").value(3))
            .andExpect(jsonPath("$.newBadges[0].badgeKey").value("MARATHON"));
    }

    @Test
    void endWorksWithoutABody() throws Exception {
        when(sessionService.endSession(12L, null)).thenReturn(StudySessionResponse.builder().id(12L).build());

        mvc.perform(patch("/api/sessions/12/end"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(12))
            .andExpect(jsonPath("$.newBadges", hasSize(0)));
    }

    @Test
    void listReturnsSessions() throws Exception {
        when(sessionService.getUserSessions(1L))
            .thenReturn(List.of(StudySessionResponse.builder().subject("Physics").durationMinutes(50).build()));

        mvc.perform(get("/api/sessions/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].subject").value("Physics"))
            .andExpect(jsonPath("$[0].durationMinutes").value(50));
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/sessions/user/2/start", "GET, /api/sessions/user/2"})
    void anotherStudentsSessionsAreRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{\"subject\":\"Physics\"}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(sessionService);
    }
}
