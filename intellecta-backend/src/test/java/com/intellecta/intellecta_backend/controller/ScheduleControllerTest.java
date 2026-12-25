package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.GeneratesSchedulerResponse;
import com.intellecta.intellecta_backend.dto.response.ScheduleBlockResponse;
import com.intellecta.intellecta_backend.service.ScheduleService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ScheduleControllerTest extends ControllerTestSupport {

    @Mock private ScheduleService scheduleService;
    @InjectMocks private ScheduleController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void generateReturnsThePlan() throws Exception {
        when(scheduleService.generate(eq(1L), argThat(r -> r != null && r.getAvailableHoursPerDay() == 4.5)))
            .thenReturn(GeneratesSchedulerResponse.builder().feasible(false).warningMessage("Not enough hours")
                .blocks(List.of(ScheduleBlockResponse.builder().courseName("Databases").priority("HIGH").build()))
                .build());

        mvc.perform(post("/api/schedule/user/1/generate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"availableHoursPerDay\":4.5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.feasible").value(false))
            .andExpect(jsonPath("$.warningMessage").value("Not enough hours"))
            .andExpect(jsonPath("$.blocks[0].courseName").value("Databases"))
            .andExpect(jsonPath("$.blocks[0].priority").value("HIGH"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "24.5"})
    void generateRejectsAnImpossibleDay(String hours) throws Exception {
        mvc.perform(post("/api/schedule/user/1/generate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"availableHoursPerDay\":" + hours + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.availableHoursPerDay").exists());

        verifyNoInteractions(scheduleService);
    }

    @Test
    void anotherStudentsScheduleIsRefused() throws Exception {
        mvc.perform(post("/api/schedule/user/2/generate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"availableHoursPerDay\":4}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(scheduleService);
    }
}
