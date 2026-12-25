package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The answers of the real login endpoint, behind a proxy that ends HTTPS as in production. */
@SpringBootTest(properties = "app.security.rate-limit=1000")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginSecurityFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private String email;

    @BeforeEach
    void createStudent() {
        email = UUID.randomUUID() + "@example.com";
        userRepository.save(new User("student", email, passwordEncoder.encode("right"), UserRoles.STUDENT));
    }

    private ResultActions login(String email, String password, String protocol) throws Exception {
        return mvc.perform(post("/api/auth/login").header("X-Forwarded-Proto", protocol)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    @Test
    void aWrongPasswordAndAnUnknownEmailGetTheSame401() throws Exception {
        for (String who : new String[] {email, "nobody@example.com"}) {
            login(who, "wrong", "https")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password."))
                .andExpect(cookie().doesNotExist("token"));
        }
    }

    @Test
    void aTakenEmailIsTheUsersMistakeAndNotAServerError() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"ada\",\"email\":\"" + email
                    + "\",\"password\":\"password1\",\"confirmPassword\":\"password1\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("An account with this email already exists."));
    }

    @Test
    void theLoginCookieIsSecureOverHttpsAndStillWorksOnLocalHttp() throws Exception {
        login(email, "right", "https").andExpect(status().isOk()).andExpect(cookie().secure("token", true));
        login(email, "right", "http").andExpect(status().isOk()).andExpect(cookie().secure("token", false));
    }

    @Test
    void aWrongHttpMethodIsNotAServerError() throws Exception {
        mvc.perform(get("/api/auth/login").header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
            .andExpect(status().isMethodNotAllowed());
    }
}
