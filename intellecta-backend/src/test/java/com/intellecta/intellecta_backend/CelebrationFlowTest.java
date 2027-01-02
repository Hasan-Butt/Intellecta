package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.Achievement;
import com.intellecta.intellecta_backend.model.BadgeDefinition;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.AchievementRepository;
import com.intellecta.intellecta_backend.repository.BadgeDefinitionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Real progress through HTTP and a real database: every event is handed out once. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CelebrationFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private AchievementRepository achievementRepository;
    @Autowired private BadgeDefinitionRepository badgeRepository;
    @Autowired private JwtUtil jwtUtil;

    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);
    private User user;

    @BeforeEach
    void createStudent() {
        user = newStudent();
    }

    private User newStudent() {
        return userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private String token(User owner) {
        return "Bearer " + jwtUtil.generateToken(owner.getEmail(), owner.getId(), owner.getRole().name());
    }

    private ResultActions claim() throws Exception {
        return mvc.perform(post("/api/users/{id}/celebrations/claim", user.getId())
            .header(HttpHeaders.AUTHORIZATION, token(user))).andExpect(status().isOk());
    }

    private void progress(long xp, int streakDays, LocalDate lastStudied) {
        User stored = userRepository.findById(user.getId()).orElseThrow();
        stored.setXp(xp);
        stored.setStreakDays(streakDays);
        stored.setLastStudyDate(lastStudied);
        userRepository.save(stored);
    }

    private void earn(String badgeKey) {
        achievementRepository.save(Achievement.builder().user(user).badgeName(badgeKey).description("Well done").build());
    }

    @Test
    void progressMadeBeforeTheFirstVisitIsNotReplayed() throws Exception {
        progress(1000, 9, today);
        earn("OLD_BADGE");

        claim().andExpect(jsonPath("$.xpGained").value(0)).andExpect(jsonPath("$.events", empty()));
        claim().andExpect(jsonPath("$.events", empty()));
    }

    @Test
    void aFinishedSessionIsCelebratedOnce() throws Exception {
        claim();
        String session = mvc.perform(post("/api/sessions/user/{id}/start", user.getId())
                .header(HttpHeaders.AUTHORIZATION, token(user))
                .contentType(MediaType.APPLICATION_JSON).content("{\"subject\":\"Physics\"}"))
            .andReturn().getResponse().getContentAsString();
        mvc.perform(patch("/api/sessions/{id}/end", (Integer) JsonPath.read(session, "$.id"))
                .header(HttpHeaders.AUTHORIZATION, token(user))
                .contentType(MediaType.APPLICATION_JSON).content("{\"pomodorosCompleted\":6}"))
            .andExpect(status().isOk());

        claim()
            .andExpect(jsonPath("$.xpGained").value(300))
            .andExpect(jsonPath("$.xp").value(300))
            .andExpect(jsonPath("$.events[0].type").value("STREAK"))
            .andExpect(jsonPath("$.events[0].streakDays").value(1))
            .andExpect(jsonPath("$.events[0].badge").doesNotExist())
            .andExpect(jsonPath("$.events[1].type").value("LEVEL_UP"))
            .andExpect(jsonPath("$.events[1].level").value(2))
            .andExpect(jsonPath("$.events[1].levelTitle").value("Beginner"));
        claim().andExpect(jsonPath("$.xpGained").value(0)).andExpect(jsonPath("$.events", empty()));
    }

    @Test
    void aSecondSessionOnTheSameDayDoesNotRepeatTheStreak() throws Exception {
        progress(0, 3, today.minusDays(1));
        claim();
        progress(50, 4, today);
        claim().andExpect(jsonPath("$.events[*].type", contains("STREAK")));

        progress(100, 4, today);

        claim().andExpect(jsonPath("$.xpGained").value(50)).andExpect(jsonPath("$.events", empty()));
    }

    @Test
    void aStreakThatHasSinceBeenMissedIsNotCelebrated() throws Exception {
        claim();
        progress(50, 5, today.minusDays(2));

        claim().andExpect(jsonPath("$.xpGained").value(50)).andExpect(jsonPath("$.events", empty()));
    }

    @Test
    void badgesArriveWithTheirNameAndRarity() throws Exception {
        String key = "FLOW_" + UUID.randomUUID();
        badgeRepository.save(BadgeDefinition.builder().badgeKey(key).displayName("Night Owl").description("Late")
            .rarity("EPIC").ruleType("NONE").ruleThreshold(1).build());
        claim();
        earn(key);

        claim()
            .andExpect(jsonPath("$.events[*].type", contains("BADGE")))
            .andExpect(jsonPath("$.events[0].badge.displayName").value("Night Owl"))
            .andExpect(jsonPath("$.events[0].badge.rarity").value("EPIC"));
        claim().andExpect(jsonPath("$.events", empty()));
    }

    @Test
    void lostXpIsNotShownAsAGain() throws Exception {
        progress(500, 0, null);
        claim();
        progress(450, 0, null);

        claim().andExpect(jsonPath("$.xpGained").value(0)).andExpect(jsonPath("$.events", empty()));
    }

    @Test
    void withAlertsOffOnlyTheXpIsReported() throws Exception {
        claim();
        progress(300, 1, today);
        User stored = userRepository.findById(user.getId()).orElseThrow();
        stored.setAchievementAlerts(false);
        userRepository.save(stored);

        claim().andExpect(jsonPath("$.xpGained").value(300)).andExpect(jsonPath("$.events", empty()));

        stored.setAchievementAlerts(true);
        userRepository.save(stored);
        claim().andExpect(jsonPath("$.events", empty()));
    }

    @Test
    void onlyOneOfSeveralTabsGetsTheEvents() throws Exception {
        claim();
        progress(300, 1, today);

        assertThat(claimAtOnce(6)).as("tabs that got the XP").isEqualTo(1);
    }

    @Test
    void severalTabsOpeningForTheFirstTimeAllGetAnAnswer() throws Exception {
        progress(300, 1, today);

        assertThat(claimAtOnce(6)).as("tabs that got the XP").isZero();
        claim().andExpect(jsonPath("$.events", empty()));
    }

    private long claimAtOnce(int tabs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tabs);
        try {
            Callable<Integer> tab = () -> JsonPath.read(claim().andReturn().getResponse().getContentAsString(), "$.xpGained");
            long winners = 0;
            for (var result : pool.invokeAll(Collections.nCopies(tabs, tab))) {
                if (result.get() > 0) winners++;
            }
            return winners;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void anotherStudentsEventsCannotBeClaimed() throws Exception {
        mvc.perform(post("/api/users/{id}/celebrations/claim", user.getId())
                .header(HttpHeaders.AUTHORIZATION, token(newStudent())))
            .andExpect(status().isUnauthorized());
    }
}
