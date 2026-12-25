package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.config.GlobalExceptionHandler;
import com.intellecta.intellecta_backend.dto.request.AddAppRuleRequestDto;
import com.intellecta.intellecta_backend.dto.request.ConfigDeployRequestDto;
import com.intellecta.intellecta_backend.dto.request.UserCreateRequestDto;
import com.intellecta.intellecta_backend.dto.request.UserPasswordResetRequestDto;
import com.intellecta.intellecta_backend.dto.request.UserUpdateRequestDto;
import com.intellecta.intellecta_backend.dto.response.AdminDashboardDto;
import com.intellecta.intellecta_backend.dto.response.AlertSummaryDto;
import com.intellecta.intellecta_backend.dto.response.AnalyticsDto;
import com.intellecta.intellecta_backend.dto.response.AppRuleDto;
import com.intellecta.intellecta_backend.dto.response.AuditLogDto;
import com.intellecta.intellecta_backend.dto.response.ModeratorStatusDto;
import com.intellecta.intellecta_backend.dto.response.PerformanceTrendDto;
import com.intellecta.intellecta_backend.dto.response.StudentPerformanceDto;
import com.intellecta.intellecta_backend.dto.response.SystemConfigDto;
import com.intellecta.intellecta_backend.dto.response.SystemIntegrityDto;
import com.intellecta.intellecta_backend.dto.response.UserResponseDto;
import com.intellecta.intellecta_backend.dto.response.UserStatsDto;
import com.intellecta.intellecta_backend.service.AdminService;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminControllerTest extends ControllerTestSupport {

    @Mock private AdminService adminService;
    @InjectMocks private AdminController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .build();
    }

    @Test
    void usersAreSearchedAndPaged() throws Exception {
        PageRequest secondPage = PageRequest.of(1, 5);
        Page<UserResponseDto> page = new PageImpl<>(
            List.of(UserResponseDto.builder().id(4L).username("ana").build()), secondPage, 6);
        when(adminService.getAllUsers("ana", secondPage)).thenReturn(page);

        mvc.perform(get("/api/admin/users").param("search", "ana").param("page", "1").param("size", "5"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].username").value("ana"))
            .andExpect(jsonPath("$.totalElements").value(6))
            .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void userSearchDefaultsToEverything() throws Exception {
        when(adminService.getAllUsers(eq(""), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mvc.perform(get("/api/admin/users"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void createUserReturnsTheNewUser() throws Exception {
        when(adminService.createUser(new UserCreateRequestDto("ana", "ana@example.com", "secret1", "STUDENT")))
            .thenReturn(UserResponseDto.builder().id(4L).username("ana").role("STUDENT").build());

        mvc.perform(post("/api/admin/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"ana","email":"ana@example.com","password":"secret1","role":"STUDENT"}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(4))
            .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void createUserRejectsInvalidFieldsAndNamesThem() throws Exception {
        mvc.perform(post("/api/admin/users").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"ana\",\"email\":\"nope\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.email").exists())
            .andExpect(jsonPath("$.fields.password").exists())
            .andExpect(jsonPath("$.fields.role").exists())
            .andExpect(jsonPath("$.fields.username").doesNotExist());

        verifyNoInteractions(adminService);
    }

    @Test
    void createUserExplainsADuplicate() throws Exception {
        when(adminService.createUser(any())).thenThrow(new IllegalArgumentException("Email already in use"));

        mvc.perform(post("/api/admin/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"ana","email":"ana@example.com","password":"secret1","role":"STUDENT"}"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Email already in use"));
    }

    @Test
    void updateUserPassesOnlyTheSuppliedFields() throws Exception {
        when(adminService.updateUser(4L, new UserUpdateRequestDto(null, "ADMIN", null)))
            .thenReturn(UserResponseDto.builder().id(4L).role("ADMIN").build());

        mvc.perform(put("/api/admin/users/4").contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void updateUserRejectsAnOverlongUsername() throws Exception {
        mvc.perform(put("/api/admin/users/4").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + "a".repeat(51) + "\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.username").exists());

        verifyNoInteractions(adminService);
    }

    @Test
    void updateUserExplainsAnUnknownUser() throws Exception {
        when(adminService.updateUser(eq(4L), any())).thenThrow(new RuntimeException("User not found"));

        mvc.perform(put("/api/admin/users/4").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("User not found"));
    }

    @Test
    void resetPasswordConfirms() throws Exception {
        mvc.perform(put("/api/admin/users/4/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"secret1\",\"confirmPassword\":\"secret1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Password reset successfully"));

        verify(adminService).resetPassword(4L, new UserPasswordResetRequestDto("secret1", "secret1"));
    }

    @Test
    void resetPasswordRejectsAShortPassword() throws Exception {
        mvc.perform(put("/api/admin/users/4/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"12345\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.password").value("Password must be between 6 and 128 characters"))
            .andExpect(jsonPath("$.fields.confirmPassword").value("Password confirmation is required"));

        verifyNoInteractions(adminService);
    }

    @Test
    void resetPasswordExplainsAMismatch() throws Exception {
        doThrow(new IllegalArgumentException("Password confirmation does not match."))
            .when(adminService).resetPassword(eq(4L), any());

        mvc.perform(put("/api/admin/users/4/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"secret1\",\"confirmPassword\":\"secret2\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Password confirmation does not match."));
    }

    @Test
    void deleteUserReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/admin/users/4")).andExpect(status().isNoContent());

        verify(adminService).deleteUser(4L);
    }

    @Test
    void deleteUserExplainsAnUnknownUser() throws Exception {
        doThrow(new RuntimeException("User not found")).when(adminService).deleteUser(4L);

        mvc.perform(delete("/api/admin/users/4"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("User not found"));
    }

    @Test
    void userStatsAreReturned() throws Exception {
        when(adminService.getUserStats())
            .thenReturn(UserStatsDto.builder().totalStudents(12).totalAdmins(2).build());

        mvc.perform(get("/api/admin/users/stats"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalStudents").value(12))
            .andExpect(jsonPath("$.totalAdmins").value(2));
    }

    @Test
    void userStatsFailureIsAServerErrorWithoutDetails() throws Exception {
        when(adminService.getUserStats()).thenThrow(new DataAccessResourceFailureException("SELECT password FROM users"));

        mvc.perform(get("/api/admin/users/stats"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }

    @Test
    void userExportIsACsvAttachmentSizedInBytes() throws Exception {
        String csv = "ID,Username\n4,Zoë\n";
        when(adminService.exportUsersCsv()).thenReturn(csv);

        mvc.perform(get("/api/admin/users/export"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"users.csv\""))
            .andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, csv.length() + 1))
            .andExpect(content().contentType("text/csv"))
            .andExpect(content().bytes(csv.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void analyticsExportCoversTheRequestedRange() throws Exception {
        when(adminService.exportAnalyticsCsv("2026-01-01", "2026-01-31")).thenReturn("Metric,Value\n");

        mvc.perform(get("/api/admin/analytics/export").param("from", "2026-01-01").param("to", "2026-01-31"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"analytics.csv\""))
            .andExpect(content().contentType("text/csv"))
            .andExpect(content().string("Metric,Value\n"));
    }

    @Test
    void performanceExportCoversTheRequestedRange() throws Exception {
        when(adminService.exportPerformanceCsv("2026-01-01", "2026-01-31")).thenReturn("ID,Trend\n");

        mvc.perform(get("/api/admin/performance/export").param("from", "2026-01-01").param("to", "2026-01-31"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"performance_trends.csv\""))
            .andExpect(content().contentType("text/csv"))
            .andExpect(content().string("ID,Trend\n"));
    }

    @Test
    void appRulesExportIsACsvAttachment() throws Exception {
        when(adminService.exportAppRulesCsv()).thenReturn("ID,App Name\n");

        mvc.perform(get("/api/admin/config/governance/export"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"app_rules.csv\""))
            .andExpect(content().contentType("text/csv"))
            .andExpect(content().string("ID,App Name\n"));
    }

    @Test
    void interventionReturnsTheOutcome() throws Exception {
        when(adminService.triggerIntervention()).thenReturn("3 students notified");

        mvc.perform(post("/api/admin/interventions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("3 students notified"));
    }

    @Test
    void dashboardIncludesAlerts() throws Exception {
        when(adminService.getDashboardOverview()).thenReturn(AdminDashboardDto.builder()
            .activeEngagement(9)
            .alerts(List.of(AlertSummaryDto.builder().id(2L).alertType("CRITICAL").build()))
            .build());

        mvc.perform(get("/api/admin/dashboard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activeEngagement").value(9))
            .andExpect(jsonPath("$.alerts[0].alertType").value("CRITICAL"));
    }

    @Test
    void dismissAlertReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/admin/alerts/2")).andExpect(status().isNoContent());

        verify(adminService).dismissAlert(2L);
    }

    @Test
    void dismissAlertExplainsAFailure() throws Exception {
        doThrow(new RuntimeException("Alert not found")).when(adminService).dismissAlert(2L);

        mvc.perform(delete("/api/admin/alerts/2"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Alert not found"));
    }

    @Test
    void analyticsCoverTheRequestedRange() throws Exception {
        when(adminService.getAnalytics("2026-01-01", "2026-01-31"))
            .thenReturn(AnalyticsDto.builder().totalUsers(14).averageQuizScore(71.5).build());

        mvc.perform(get("/api/admin/analytics").param("from", "2026-01-01").param("to", "2026-01-31"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalUsers").value(14))
            .andExpect(jsonPath("$.averageQuizScore").value(71.5));
    }

    @Test
    void analyticsRangeIsOptional() throws Exception {
        when(adminService.getAnalytics("", "")).thenReturn(AnalyticsDto.builder().totalUsers(14).build());

        mvc.perform(get("/api/admin/analytics"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalUsers").value(14));
    }

    @Test
    void auditLogsAreReturned() throws Exception {
        when(adminService.getAuditLogs())
            .thenReturn(List.of(AuditLogDto.builder().userId("u_ana").status("COMPLETED").build()));

        mvc.perform(get("/api/admin/audit"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].userId").value("u_ana"))
            .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }

    @Test
    void auditLogFailureIsAServerErrorWithoutDetails() throws Exception {
        when(adminService.getAuditLogs()).thenThrow(new DataAccessResourceFailureException("SELECT password FROM users"));

        mvc.perform(get("/api/admin/audit"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }

    @Test
    void integrityIsReturned() throws Exception {
        when(adminService.getSystemIntegrity())
            .thenReturn(SystemIntegrityDto.builder().integrityScore(97).nodeStatus("HEALTHY").build());

        mvc.perform(get("/api/admin/integrity"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.integrityScore").value(97))
            .andExpect(jsonPath("$.nodeStatus").value("HEALTHY"));
    }

    @Test
    void integrityFailureIsAServerErrorWithoutDetails() throws Exception {
        when(adminService.getSystemIntegrity()).thenThrow(new DataAccessResourceFailureException("SELECT password FROM users"));

        mvc.perform(get("/api/admin/integrity"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }

    @Test
    void performanceTrendsUseSearchAndRange() throws Exception {
        when(adminService.getPerformanceTrends("ana", "2026-01-01", "2026-01-31"))
            .thenReturn(PerformanceTrendDto.builder().totalStudents(1).weakTopics(List.of("Sorting")).build());

        mvc.perform(get("/api/admin/performance").param("search", "ana")
                .param("from", "2026-01-01").param("to", "2026-01-31"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalStudents").value(1))
            .andExpect(jsonPath("$.weakTopics[0]").value("Sorting"));
    }

    @Test
    void performanceFiltersAreOptional() throws Exception {
        when(adminService.getPerformanceTrends("", "", ""))
            .thenReturn(PerformanceTrendDto.builder().totalStudents(30).build());

        mvc.perform(get("/api/admin/performance"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalStudents").value(30));
    }

    @Test
    void studentPerformanceIsReturned() throws Exception {
        when(adminService.getStudentPerformance(4L))
            .thenReturn(StudentPerformanceDto.builder().id(4L).averageScore(82.5).trend("UP").build());

        mvc.perform(get("/api/admin/performance/student/4"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.averageScore").value(82.5))
            .andExpect(jsonPath("$.trend").value("UP"));
    }

    @Test
    void studentPerformanceExplainsAnUnknownStudent() throws Exception {
        when(adminService.getStudentPerformance(4L)).thenThrow(new RuntimeException("Student not found"));

        mvc.perform(get("/api/admin/performance/student/4"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Student not found"));
    }

    @Test
    void configIsReturned() throws Exception {
        when(adminService.getSystemConfig())
            .thenReturn(SystemConfigDto.builder().deepWorkMultiplier(1.5).leaderboardResetCycle("Weekly").build());

        mvc.perform(get("/api/admin/config"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.deepWorkMultiplier").value(1.5))
            .andExpect(jsonPath("$.leaderboardResetCycle").value("Weekly"));
    }

    @Test
    void configFailureIsAServerErrorWithoutDetails() throws Exception {
        when(adminService.getSystemConfig()).thenThrow(new DataAccessResourceFailureException("SELECT password FROM users"));

        mvc.perform(get("/api/admin/config"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }

    @Test
    void deployConfigAppliesEverySetting() throws Exception {
        when(adminService.deployConfig(new ConfigDeployRequestDto(2.0, -0.5, 10, "Monthly")))
            .thenReturn(SystemConfigDto.builder().deepWorkMultiplier(2.0).deployedBy("Admin").build());

        mvc.perform(patch("/api/admin/config/deploy").contentType(MediaType.APPLICATION_JSON).content("""
                {"deepWorkMultiplier":2.0,"contextSwitchPenalty":-0.5,"idleDecayRate":10,
                 "leaderboardResetCycle":"Monthly"}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.deepWorkMultiplier").value(2.0))
            .andExpect(jsonPath("$.deployedBy").value("Admin"));
    }

    @Test
    void deployConfigRejectsABlankResetCycle() throws Exception {
        mvc.perform(patch("/api/admin/config/deploy").contentType(MediaType.APPLICATION_JSON).content("""
                {"deepWorkMultiplier":2.0,"contextSwitchPenalty":-0.5,"idleDecayRate":10,
                 "leaderboardResetCycle":""}"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.leaderboardResetCycle").exists());

        verifyNoInteractions(adminService);
    }

    @Test
    void deployConfigExplainsAFailure() throws Exception {
        when(adminService.deployConfig(any())).thenThrow(new RuntimeException("Unknown cycle"));

        mvc.perform(patch("/api/admin/config/deploy").contentType(MediaType.APPLICATION_JSON).content("""
                {"deepWorkMultiplier":2.0,"contextSwitchPenalty":-0.5,"idleDecayRate":10,
                 "leaderboardResetCycle":"Hourly"}"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Unknown cycle"));
    }

    @Test
    void leaderboardResetReturnsTheUpdatedConfig() throws Exception {
        when(adminService.forceLeaderboardReset())
            .thenReturn(SystemConfigDto.builder().nextSyncWindow("Mon 00:00").build());

        mvc.perform(post("/api/admin/config/leaderboard/reset"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nextSyncWindow").value("Mon 00:00"));
    }

    @Test
    void leaderboardResetExplainsAFailure() throws Exception {
        when(adminService.forceLeaderboardReset()).thenThrow(new RuntimeException("No config"));

        mvc.perform(post("/api/admin/config/leaderboard/reset"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("No config"));
    }

    @Test
    void appRulesAreFilteredByType() throws Exception {
        when(adminService.getAppRules("BLACKLIST"))
            .thenReturn(List.of(AppRuleDto.builder().id(1L).appName("TikTok").type("BLACKLIST").build()));

        mvc.perform(get("/api/admin/config/governance").param("type", "BLACKLIST"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].appName").value("TikTok"));
    }

    @Test
    void appRuleTypeIsOptional() throws Exception {
        when(adminService.getAppRules("")).thenReturn(List.of(AppRuleDto.builder().id(1L).build()));

        mvc.perform(get("/api/admin/config/governance"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void addAppRuleReturnsTheSavedRule() throws Exception {
        when(adminService.addAppRule(new AddAppRuleRequestDto("TikTok", "BLACKLIST")))
            .thenReturn(AppRuleDto.builder().id(1L).appName("TikTok").type("BLACKLIST").build());

        mvc.perform(post("/api/admin/config/governance").contentType(MediaType.APPLICATION_JSON)
                .content("{\"appName\":\"TikTok\",\"type\":\"BLACKLIST\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.type").value("BLACKLIST"));
    }

    @Test
    void addAppRuleRejectsMissingFieldsAndNamesThem() throws Exception {
        mvc.perform(post("/api/admin/config/governance").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.appName").exists())
            .andExpect(jsonPath("$.fields.type").exists());

        verifyNoInteractions(adminService);
    }

    @Test
    void addAppRuleExplainsADuplicate() throws Exception {
        when(adminService.addAppRule(any())).thenThrow(new IllegalArgumentException("Already in the BLACKLIST."));

        mvc.perform(post("/api/admin/config/governance").contentType(MediaType.APPLICATION_JSON)
                .content("{\"appName\":\"TikTok\",\"type\":\"BLACKLIST\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Already in the BLACKLIST."));
    }

    @Test
    void deleteAppRuleReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/admin/config/governance/1")).andExpect(status().isNoContent());

        verify(adminService).deleteAppRule(1L);
    }

    @Test
    void deleteAppRuleExplainsAnUnknownRule() throws Exception {
        doThrow(new RuntimeException("Rule not found.")).when(adminService).deleteAppRule(1L);

        mvc.perform(delete("/api/admin/config/governance/1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Rule not found."));
    }

    @Test
    void moderatorStatusIsReturned() throws Exception {
        when(adminService.getModeratorStatus())
            .thenReturn(ModeratorStatusDto.builder().moderatorCount(3).avatars(List.of("AN")).build());

        mvc.perform(get("/api/admin/config/moderators"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.moderatorCount").value(3))
            .andExpect(jsonPath("$.avatars[0]").value("AN"));
    }

    @Test
    void moderatorStatusFailureIsAServerErrorWithoutDetails() throws Exception {
        when(adminService.getModeratorStatus()).thenThrow(new DataAccessResourceFailureException("SELECT password FROM users"));

        mvc.perform(get("/api/admin/config/moderators"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.message").value("An unexpected error occurred"));
    }
}
