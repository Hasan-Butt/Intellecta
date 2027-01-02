package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A session gives its XP once, however often it is ended, and every page's data has it right away. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SessionXpFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private JwtUtil jwtUtil;

    private User user;

    @BeforeEach
    void createStudent() {
        user = userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private String send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), user.getRole().name()))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private int startSession() throws Exception {
        return JsonPath.read(send(post("/api/sessions/user/{id}/start", user.getId()), "{\"subject\":\"Physics\"}"), "$.id");
    }

    private String end(int sessionId) throws Exception {
        return send(patch("/api/sessions/{id}/end", sessionId), "{\"pomodorosCompleted\":6}");
    }

    @Test
    void everythingThatShowsProgressHasItAsSoonAsTheSessionEnds() throws Exception {
        int xpEarned = JsonPath.read(end(startSession()), "$.xpEarned");

        assertThat(xpEarned).isEqualTo(300);
        String dashboard = send(get("/api/dashboard/user/{id}", user.getId()), "");
        assertThat((Integer) JsonPath.read(dashboard, "$.currentXp")).isEqualTo(300);
        assertThat((Integer) JsonPath.read(dashboard, "$.level")).isEqualTo(2);
        assertThat((Integer) JsonPath.read(dashboard, "$.streakDays")).isEqualTo(1);
        String profile = send(get("/api/users/{id}/profile", user.getId()), "");
        assertThat((Integer) JsonPath.read(profile, "$.streakDays")).isEqualTo(1);
        String board = send(get("/api/leaderboards/global/{id}", user.getId()), "");
        List<Integer> xp = JsonPath.read(board, "$[?(@.userId == " + user.getId() + ")].xp");
        assertThat(xp).containsExactly(300);
    }

    @Test
    void endingTheSameSessionManyTimesAtOnceGivesTheXpOnce() throws Exception {
        int sessionId = startSession();
        int requests = 6;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        try {
            Callable<Integer> request = () -> JsonPath.read(end(sessionId), "$.xpEarned");
            for (var answer : pool.invokeAll(Collections.nCopies(requests, request))) {
                assertThat(answer.get()).isEqualTo(300);
            }
        } finally {
            pool.shutdownNow();
        }

        User stored = userRepository.findById(user.getId()).orElseThrow();
        assertThat(stored.getXp()).isEqualTo(300);
        assertThat(stored.getStreakDays()).isEqualTo(1);
    }
}
