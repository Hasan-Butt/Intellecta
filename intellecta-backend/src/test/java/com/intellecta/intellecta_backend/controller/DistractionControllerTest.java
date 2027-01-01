package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.model.DistractionEntry;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.DistractionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DistractionControllerTest extends ControllerTestSupport {

    @Mock private DistractionRepository distractionRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private DistractionController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @ParameterizedTest
    @CsvSource({
        "0 min, LOW", "1 min, LOW",
        "2 min, MODERATE", "3 min, MODERATE",
        "4 min, HIGH", "25 min, HIGH",
        "a while, MODERATE", "99999999999 min, MODERATE"
    })
    void impactIsDerivedFromTheDurationNotTheClient(String duration, String impact) throws Exception {
        User student = AuthTestSupport.student(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));
        when(distractionRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        mvc.perform(post("/api/distractions/user/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Phone\",\"impact\":\"NONE\",\"duration\":\"" + duration + "\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.reason").value("Phone"))
            .andExpect(jsonPath("$.duration").value(duration))
            .andExpect(jsonPath("$.impact").value(impact));

        verify(distractionRepository).save(argThat(e -> e.getUser() == student && impact.equals(e.getImpact())));
    }

    @Test
    void durationIsOptional() throws Exception {
        when(userRepository.findById(1L)).thenReturn(Optional.of(AuthTestSupport.student(1L)));
        when(distractionRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        mvc.perform(post("/api/distractions/user/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Tab Switch during Work\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.impact").value("MODERATE"));
    }

    @Test
    void logRejectsABlankReason() throws Exception {
        mvc.perform(post("/api/distractions/user/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"duration\":\"5 min\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.reason").exists());

        verifyNoInteractions(distractionRepository, userRepository);
    }

    @Test
    void nothingIsSavedForAnUnknownUser() throws Exception {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        mvc.perform(post("/api/distractions/user/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Phone\"}"))
            .andExpect(jsonPath("$.message").value("User not found"));

        verifyNoInteractions(distractionRepository);
    }

    @Test
    void logsExposeTheEntryButNotItsUser() throws Exception {
        when(distractionRepository.findByUserIdOrderByLoggedAtDesc(1L)).thenReturn(List.of(
            DistractionEntry.builder().id(8L).user(AuthTestSupport.student(1L)).reason("Phone").duration("5 min")
                .impact("HIGH").loggedAt(LocalDateTime.of(2026, 5, 1, 9, 30, 15)).build()));

        mvc.perform(get("/api/distractions/user/1/logs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(8))
            .andExpect(jsonPath("$[0].reason").value("Phone"))
            .andExpect(jsonPath("$[0].duration").value("5 min"))
            .andExpect(jsonPath("$[0].impact").value("HIGH"))
            .andExpect(jsonPath("$[0].loggedAt").value("2026-05-01T09:30:15"))
            .andExpect(jsonPath("$[0].user").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/distractions/user/2", "GET, /api/distractions/user/2/logs"})
    void anotherStudentsDistractionsAreRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Phone\"}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(distractionRepository, userRepository);
    }
}
