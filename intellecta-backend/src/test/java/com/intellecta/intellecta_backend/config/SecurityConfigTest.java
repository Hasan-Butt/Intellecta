package com.intellecta.intellecta_backend.config;

import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercises the real filter chain, so URL access rules cannot silently change. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityConfigTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtUtil jwtUtil;

    private String bearer(String role) {
        return "Bearer " + jwtUtil.generateToken(role.toLowerCase() + "@example.com", 1L, role);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/subjects/user/1", "/api/courses/user/1", "/api/admin/users", "/api/quizzes"})
    void apiNeedsAuthentication(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenIsAccepted() throws Exception {
        mvc.perform(get("/api/subjects/user/1").header(HttpHeaders.AUTHORIZATION, bearer("STUDENT")))
            .andExpect(status().isOk());
    }

    @Test
    void tamperedTokenIsRefused() throws Exception {
        mvc.perform(get("/api/subjects/user/1").header(HttpHeaders.AUTHORIZATION, bearer("STUDENT") + "x"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void studentsCannotUseAdminEndpoints() throws Exception {
        mvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, bearer("STUDENT")))
            .andExpect(status().isForbidden());
    }

    @Test
    void studentsCannotCreateQuizzes() throws Exception {
        mvc.perform(post("/api/quizzes").header(HttpHeaders.AUTHORIZATION, bearer("STUDENT"))
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void adminsCanUseAdminEndpoints() throws Exception {
        mvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")))
            .andExpect(status().isOk());
    }
}
