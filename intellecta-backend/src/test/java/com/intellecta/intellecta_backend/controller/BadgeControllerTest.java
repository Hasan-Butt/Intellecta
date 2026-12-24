package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.BadgeDefinitionResponse;
import com.intellecta.intellecta_backend.service.BadgeDefinitionService;
import com.intellecta.intellecta_backend.service.GamificationService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BadgeControllerTest extends ControllerTestSupport {

    @Mock private BadgeDefinitionService badgeService;
    @Mock private GamificationService gamificationService;
    @InjectMocks private BadgeController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void adminListIncludesUnlockStatistics() throws Exception {
        when(badgeService.getAllBadges()).thenReturn(List.of(
            BadgeDefinitionResponse.builder().badgeKey("NIGHT_OWL").unlockCount(4L).unlockPercentage(40.0).build()));

        mvc.perform(get("/api/admin/badges"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].badgeKey").value("NIGHT_OWL"))
            .andExpect(jsonPath("$[0].unlockCount").value(4))
            .andExpect(jsonPath("$[0].unlockPercentage").value(40.0));
    }

    @Test
    void createReturnsTheSavedBadge() throws Exception {
        when(badgeService.createBadge(argThat(r -> r != null && "Night Owl".equals(r.getDisplayName())
            && "RARE".equals(r.getRarity()) && r.getRuleThreshold() == 5 && "NIGHT_OWL".equals(r.getBadgeKey()))))
            .thenReturn(BadgeDefinitionResponse.builder().id(3L).badgeKey("NIGHT_OWL").build());

        mvc.perform(post("/api/admin/badges").contentType(MediaType.APPLICATION_JSON).content("""
                {"displayName":"Night Owl","rarity":"RARE","ruleThreshold":5,"badgeKey":"NIGHT_OWL"}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(3))
            .andExpect(jsonPath("$.badgeKey").value("NIGHT_OWL"));
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/admin/badges", "PUT, /api/admin/badges/NIGHT_OWL"})
    void savingRejectsMissingFieldsAndNamesThem(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.displayName").exists())
            .andExpect(jsonPath("$.fields.rarity").exists());

        verifyNoInteractions(badgeService);
    }

    @Test
    void updateTargetsTheBadgeInThePath() throws Exception {
        when(badgeService.updateBadge(eq("NIGHT_OWL"), argThat(r -> r != null && "Owl".equals(r.getDisplayName()))))
            .thenReturn(BadgeDefinitionResponse.builder().badgeKey("NIGHT_OWL").displayName("Owl").build());

        mvc.perform(put("/api/admin/badges/NIGHT_OWL").contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Owl\",\"rarity\":\"RARE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value("Owl"));
    }

    @Test
    void imageUrlIsReadFromTheBody() throws Exception {
        when(badgeService.setImageUrl("NIGHT_OWL", "https://cdn.example.com/owl.png")).thenReturn(
            BadgeDefinitionResponse.builder().imageUrl("https://cdn.example.com/owl.png").build());

        mvc.perform(post("/api/admin/badges/NIGHT_OWL/image").contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageUrl\":\"https://cdn.example.com/owl.png\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.com/owl.png"));
    }

    @Test
    void deleteConfirms() throws Exception {
        mvc.perform(delete("/api/admin/badges/NIGHT_OWL"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Badge deleted"));

        verify(badgeService).deleteBadge("NIGHT_OWL");
    }

    @Test
    void deletingASystemBadgeIsABadRequest() throws Exception {
        doThrow(new IllegalStateException("Cannot delete system-defined badges"))
            .when(badgeService).deleteBadge("NIGHT_OWL");

        mvc.perform(delete("/api/admin/badges/NIGHT_OWL"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Cannot delete system-defined badges"));
    }

    @Test
    void newlyEarnedBadgesAreAwardedBeforeListingAll() throws Exception {
        when(badgeService.getAllBadgesForStudent(1L)).thenReturn(List.of(
            BadgeDefinitionResponse.builder().badgeKey("NIGHT_OWL").earned(true).build(),
            BadgeDefinitionResponse.builder().badgeKey("MARATHON").earned(false).build()));

        mvc.perform(get("/api/achievements/user/1/all"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)));

        InOrder order = inOrder(gamificationService, badgeService);
        order.verify(gamificationService).checkAndAwardBadges(1L);
        order.verify(badgeService).getAllBadgesForStudent(1L);
    }

    @Test
    void earnedListLeavesOutLockedBadges() throws Exception {
        when(badgeService.getAllBadgesForStudent(1L)).thenReturn(List.of(
            BadgeDefinitionResponse.builder().badgeKey("NIGHT_OWL").earned(true).build(),
            BadgeDefinitionResponse.builder().badgeKey("MARATHON").earned(false).build()));

        mvc.perform(get("/api/achievements/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].badgeKey").value("NIGHT_OWL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/achievements/user/2", "/api/achievements/user/2/all"})
    void anotherStudentsAchievementsAreRefused(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());

        verifyNoInteractions(badgeService, gamificationService);
    }
}
