package com.intellecta.intellecta_backend;

import com.intellecta.intellecta_backend.enums.TopicStatus;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.Notes;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.NotesRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The queue through HTTP and a real database, on a clock the test can move. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private TopicRepository topicRepository;
    @Autowired private NotesRepository notesRepository;
    @Autowired private JwtUtil jwtUtil;
    @MockitoBean private Clock clock;

    private final LocalDate start = LocalDate.now(ZoneOffset.UTC).plusDays(1);
    private User user;
    private Topic topic;
    private Notes note;

    @BeforeEach
    void createStudent() {
        user = newStudent();
        Subject subject = subjectRepository.save(Subject.builder().name("Algebra").user(user).build());
        topic = topicRepository.save(Topic.builder().title("Vectors").description("Direction").subject(subject).build());
        note = notesRepository.save(Notes.builder().title("Formulas").content("<b>x</b>").user(user).build());
        today(start);
    }

    private User newStudent() {
        return userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private void today(LocalDate day) {
        when(clock.instant()).thenReturn(day.atTime(12, 0).toInstant(ZoneOffset.UTC));
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT"));
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(request);
    }

    private void setStatus(TopicStatus status) throws Exception {
        send(put("/api/topics/bulk-status"),
            "{\"updates\":[{\"id\":" + topic.getId() + ",\"status\":\"" + status + "\"}]}").andExpect(status().isOk());
    }

    private void toggleNoteFlag() throws Exception {
        send(patch("/api/notes/user/" + user.getId() + "/" + note.getId() + "/review"), null).andExpect(status().isOk());
    }

    private ResultActions answer(String item, boolean remembered) throws Exception {
        return send(post("/api/reviews/" + item), "{\"remembered\":" + remembered + "}");
    }

    private ResultActions queue(int size) throws Exception {
        return send(get("/api/reviews"), null).andExpect(status().isOk()).andExpect(jsonPath("$.due.length()").value(size));
    }

    @Test
    void aLearnedTopicComesBackAfterEachInterval() throws Exception {
        setStatus(TopicStatus.REVIEWED);
        queue(0).andExpect(jsonPath("$.nextDueOn").value(start.plusDays(1).toString()));

        LocalDate day = start;
        for (int wait : new int[] {1, 3, 7, 14}) {
            day = day.plusDays(wait);
            today(day);
            queue(1).andExpect(jsonPath("$.due[0].type").value("TOPIC"))
                .andExpect(jsonPath("$.due[0].title").value("Vectors"))
                .andExpect(jsonPath("$.due[0].subtitle").value("Algebra · Due today"));
            answer("TOPIC/" + topic.getId(), true).andExpect(status().isOk());
        }
        queue(0).andExpect(jsonPath("$.nextDueOn").isEmpty());
    }

    @Test
    void aFlaggedNoteIsDueAtOnceAndStaysFlaggedUntilItsLastReview() throws Exception {
        toggleNoteFlag();

        LocalDate day = start;
        for (int wait : new int[] {0, 1, 3, 7, 14}) {
            day = day.plusDays(wait);
            today(day);
            queue(1).andExpect(jsonPath("$.due[0].type").value("NOTE"))
                .andExpect(jsonPath("$.due[0].content").value("<b>x</b>"));
            answer("NOTE/" + note.getId(), true);
        }
        send(get("/api/notes/user/" + user.getId()), null).andExpect(jsonPath("$[0].flaggedForReview").value(false));
    }

    @Test
    void forgettingStartsAgainAtOneDay() throws Exception {
        setStatus(TopicStatus.MASTERED);
        today(start.plusDays(1));
        answer("TOPIC/" + topic.getId(), true).andExpect(jsonPath("$.nextDueOn").value(start.plusDays(4).toString()));

        today(start.plusDays(4));
        answer("TOPIC/" + topic.getId(), false).andExpect(jsonPath("$.nextDueOn").value(start.plusDays(5).toString()));
    }

    @Test
    void answeringTwiceDoesNotSkipAnInterval() throws Exception {
        toggleNoteFlag();

        answer("NOTE/" + note.getId(), true).andExpect(jsonPath("$.nextDueOn").value(start.plusDays(1).toString()));
        answer("NOTE/" + note.getId(), true).andExpect(jsonPath("$.nextDueOn").value(start.plusDays(1).toString()));
    }

    @Test
    void unflaggingANoteForgetsItsProgress() throws Exception {
        toggleNoteFlag();
        answer("NOTE/" + note.getId(), true);
        queue(0);

        toggleNoteFlag();
        toggleNoteFlag();

        queue(1);
    }

    @Test
    void theMostOverdueItemComesFirstAndTheDashboardShowsTheSameQueue() throws Exception {
        setStatus(TopicStatus.REVIEWED);
        today(start.plusDays(3));
        toggleNoteFlag();

        queue(2).andExpect(jsonPath("$.due[0].type").value("NOTE")).andExpect(jsonPath("$.due[1].type").value("TOPIC"));
        send(get("/api/dashboard/user/" + user.getId()), null).andExpect(status().isOk())
            .andExpect(jsonPath("$.reviewQueueCount").value(2))
            .andExpect(jsonPath("$.reviewQueue[?(@.type == 'TOPIC')].overdueDays").value(2));
    }

    @Test
    void anotherStudentCannotSeeOrAnswerTheItems() throws Exception {
        toggleNoteFlag();
        user = newStudent();

        queue(0);
        answer("NOTE/" + note.getId(), true).andExpect(status().isUnauthorized());
        answer("TOPIC/" + topic.getId(), true).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "NOTE/999999999 | {\"remembered\":true}",
        "LECTURE/1      | {\"remembered\":true}",
        "NOTE/1         | {}"
    })
    void badAnswersAreTheCallersFault(String item, String body) throws Exception {
        send(post("/api/reviews/" + item), body).andExpect(status().isBadRequest());
    }
}
