package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.LeaderboardEntryDTO;
import com.intellecta.intellecta_backend.dto.response.PeerComparisonDTO;
import com.intellecta.intellecta_backend.service.LeaderboardService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LeaderboardControllerTest extends ControllerTestSupport {

    @Mock private LeaderboardService leaderboardService;
    @InjectMocks private LeaderboardController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void globalBoardFlagsTheCurrentUser() throws Exception {
        when(leaderboardService.getGlobalLeaderboard(1L)).thenReturn(List.of(
            LeaderboardEntryDTO.builder().rank(1).userId(1L).xp(900).isCurrentUser(true).build()));

        mvc.perform(get("/api/leaderboards/global/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].rank").value(1))
            .andExpect(jsonPath("$[0].xp").value(900))
            .andExpect(jsonPath("$[0].currentUser").value(true));
    }

    @Test
    void categoriesAreNotMistakenForAUserId() throws Exception {
        when(leaderboardService.getSectionalCategories()).thenReturn(List.of("Computer Science", "Physics"));

        mvc.perform(get("/api/leaderboards/sectional/categories"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[1]").value("Physics"));
    }

    @Test
    void sectionalBoardUsesTheRequestedCategory() throws Exception {
        when(leaderboardService.getSectionalLeaderboard(1L, "Physics"))
            .thenReturn(List.of(LeaderboardEntryDTO.builder().discipline("Physics").build()));

        mvc.perform(get("/api/leaderboards/sectional/1").param("category", "Physics"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].discipline").value("Physics"));
    }

    @Test
    void sectionalBoardDefaultsToComputerScience() throws Exception {
        when(leaderboardService.getSectionalLeaderboard(1L, "Computer Science"))
            .thenReturn(List.of(LeaderboardEntryDTO.builder().discipline("Computer Science").build()));

        mvc.perform(get("/api/leaderboards/sectional/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].discipline").value("Computer Science"));
    }

    @Test
    void studentsCanCompareThemselvesWithAPeer() throws Exception {
        when(leaderboardService.comparePeers(1L, 2L)).thenReturn(PeerComparisonDTO.builder()
            .me(PeerComparisonDTO.PeerStatsDTO.builder().userId(1L).globalRank(3).build())
            .peer(PeerComparisonDTO.PeerStatsDTO.builder().userId(2L).globalRank(1).build())
            .build());

        mvc.perform(get("/api/leaderboards/compare/1/2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.me.globalRank").value(3))
            .andExpect(jsonPath("$.peer.globalRank").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/leaderboards/global/2", "/api/leaderboards/sectional/2", "/api/leaderboards/compare/2/1"
    })
    void viewingAsAnotherStudentIsRefused(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());

        verifyNoInteractions(leaderboardService);
    }
}
