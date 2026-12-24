package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.DashboardResponse;
import com.intellecta.intellecta_backend.service.DashboardService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DashboardControllerTest extends ControllerTestSupport {

    @Mock private DashboardService dashboardService;
    @InjectMocks private DashboardController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void dashboardIsReturned() throws Exception {
        when(dashboardService.getDashboard(1L)).thenReturn(DashboardResponse.builder()
            .username("ana").streakDays(4).dailyGoalPct(50)
            .recentBadges(List.of(DashboardResponse.BadgeDTO.builder().key("NIGHT_OWL").build()))
            .build());

        mvc.perform(get("/api/dashboard/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("ana"))
            .andExpect(jsonPath("$.streakDays").value(4))
            .andExpect(jsonPath("$.dailyGoalPct").value(50))
            .andExpect(jsonPath("$.recentBadges[0].key").value("NIGHT_OWL"));
    }

    @Test
    void dailyGoalIsUpdated() throws Exception {
        mvc.perform(patch("/api/dashboard/user/1/goal").param("hours", "3.5")).andExpect(status().isOk());

        verify(dashboardService).updateDailyGoal(1L, 3.5);
    }

    @ParameterizedTest
    @CsvSource({"GET, /api/dashboard/user/2", "PATCH, /api/dashboard/user/2/goal?hours=3"})
    void anotherStudentsDashboardIsRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path)).andExpect(status().isUnauthorized());

        verifyNoInteractions(dashboardService);
    }
}
