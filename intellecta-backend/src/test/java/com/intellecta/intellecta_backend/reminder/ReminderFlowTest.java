package com.intellecta.intellecta_backend.reminder;

import com.intellecta.intellecta_backend.enums.TopicStatus;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.*;
import com.intellecta.intellecta_backend.repository.*;
import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reminders are set to 18:00 in Karachi, which is 13:00 UTC. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReminderFlowTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 3, 10);
    private static final Instant AT_SIX = Instant.parse("2027-03-10T13:00:30Z");

    @Autowired private MockMvc mvc;
    @Autowired private ReminderJob job;
    @Autowired private ReminderDeviceRepository deviceRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private ExamRepository examRepository;
    @Autowired private TopicRepository topicRepository;
    @Autowired private StudyPlanRepository studyPlanRepository;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private JsonMapper jsonMapper;
    @MockitoBean private PushSender pushSender;

    private final String endpoint = "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
    private User sara;

    @BeforeEach
    void createStudent() {
        deviceRepository.deleteAll();
        sara = newStudent();
        when(pushSender.isConfigured()).thenReturn(true);
        when(pushSender.getPublicKey()).thenReturn("public-key");
        when(pushSender.send(any(), any())).thenReturn(PushSender.Result.SENT);
    }

    private User newStudent() {
        return userRepository.save(new User("student", UUID.randomUUID() + "@example.com", "hashed", UserRoles.STUDENT));
    }

    private ResultActions send(User user, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.AUTHORIZATION,
            "Bearer " + jwtUtil.generateToken(user.getEmail(), user.getId(), "STUDENT")));
    }

    private ResultActions save(User user, String address, String zone, String settings) throws Exception {
        return send(user, put("/api/reminders/device").content("""
            {"endpoint":"%s","p256dh":"%s","auth":"%s","timeZone":"%s","settings":%s}"""
            .formatted(address, "B".repeat(87), "a".repeat(22), zone, settings)));
    }

    private void turnOn(boolean studyBlocks, boolean reviews, boolean exams) throws Exception {
        save(sara, endpoint, "Asia/Karachi", "{\"studyBlocks\":%s,\"reviews\":%s,\"exams\":%s,\"remindAt\":\"18:00\"}"
            .formatted(studyBlocks, reviews, exams)).andExpect(status().isNoContent());
    }

    private ResultActions find(User user) throws Exception {
        return send(user, post("/api/reminders/device/find").content("{\"endpoint\":\"" + endpoint + "\"}"));
    }

    /** One subject with a two-hour block and a topic review today, and an exam tomorrow. */
    private void createWork() {
        Subject physics = subjectRepository.save(Subject.builder().name("Physics").user(sara).build());
        Course course = courseRepository.save(Course.builder().user(sara).courseName("Physics").subject(physics)
            .examDate(TODAY.plusDays(1)).build());
        examRepository.save(Exam.builder().name("Midterm").examDate(TODAY.plusDays(1)).subject(physics).build());
        examRepository.save(Exam.builder().name("Final").examDate(TODAY.plusDays(5)).subject(physics).build());
        Topic topic = Topic.builder().title("Optics").subject(physics).build();
        topic.changeStatus(TopicStatus.REVIEWED, TODAY.minusDays(1));
        topicRepository.save(topic);
        studyPlanRepository.save(StudyPlan.builder().userId(sara.getId()).startDate(TODAY).hoursPerDay(2)
            .blocks(new ArrayList<>(List.of(new StudyPlanBlock(course.getId(), TODAY, 90),
                new StudyPlanBlock(course.getId(), TODAY.plusDays(1), 120)))).build());
    }

    private Reminder sentReminder() {
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(pushSender).send(any(), payload.capture());
        return jsonMapper.readValue(payload.getValue(), Reminder.class);
    }

    @Test
    void remindersAreOffUntilTheStudentTurnsThemOnAndCanBeTurnedOffAgain() throws Exception {
        send(sara, get("/api/reminders")).andExpect(jsonPath("$.publicKey").value("public-key"));
        find(sara).andExpect(status().isNoContent());

        turnOn(true, false, true);
        find(sara).andExpect(status().isOk())
            .andExpect(jsonPath("$.studyBlocks").value(true))
            .andExpect(jsonPath("$.reviews").value(false))
            .andExpect(jsonPath("$.remindAt", containsString("18:00")));

        send(sara, post("/api/reminders/device/remove").content("{\"endpoint\":\"" + endpoint + "\"}"))
            .andExpect(status().isNoContent());
        find(sara).andExpect(status().isNoContent());
        assertThat(deviceRepository.findAll()).isEmpty();
    }

    @Test
    void sendsOneReminderADayWithEverythingTheStudentChose() throws Exception {
        createWork();
        turnOn(true, true, true);

        job.sendDueReminders(AT_SIX.minusSeconds(60));
        verify(pushSender, never()).send(any(), any());

        job.sendDueReminders(AT_SIX);
        job.sendDueReminders(AT_SIX.plusSeconds(60));

        Reminder reminder = sentReminder();
        assertThat(reminder.body()).isEqualTo("Physics Midterm is tomorrow.\nStudy today: Physics 1.5h.\n1 review is due.");
        assertThat(reminder.link()).isEqualTo("/schedule");

        job.sendDueReminders(AT_SIX.plusSeconds(24 * 60 * 60));
        verify(pushSender, times(2)).send(any(), any());
    }

    @Test
    void leavesOutWhatTheStudentTurnedOff() throws Exception {
        createWork();
        turnOn(false, true, false);

        job.sendDueReminders(AT_SIX);

        assertThat(sentReminder()).isEqualTo(new Reminder("Your study plan for today", "1 review is due.", "/light-review"));
    }

    @Test
    void sendsNothingWhenThereIsNothingToDo() throws Exception {
        turnOn(true, true, true);

        job.sendDueReminders(AT_SIX);

        verify(pushSender, never()).send(any(), any());
    }

    @Test
    void aReminderThatIsHoursLateIsSkipped() throws Exception {
        createWork();
        turnOn(true, true, true);

        job.sendDueReminders(AT_SIX.plusSeconds(2 * 60 * 60));

        verify(pushSender, never()).send(any(), any());
    }

    @Test
    void forgetsADeviceThatIsGoneButKeepsOneThatOnlyFailed() throws Exception {
        createWork();
        turnOn(true, true, true);

        when(pushSender.send(any(), any())).thenReturn(PushSender.Result.FAILED);
        job.sendDueReminders(AT_SIX);
        assertThat(deviceRepository.findAll()).hasSize(1);

        when(pushSender.send(any(), any())).thenReturn(PushSender.Result.DEVICE_GONE);
        job.sendDueReminders(AT_SIX.plusSeconds(24 * 60 * 60));
        assertThat(deviceRepository.findAll()).isEmpty();
    }

    @Test
    void oneFailingDeviceDoesNotStopTheOthers() throws Exception {
        createWork();
        turnOn(true, true, true);
        save(sara, endpoint + "-2", "Asia/Karachi",
            "{\"studyBlocks\":true,\"reviews\":true,\"exams\":true,\"remindAt\":\"18:00\"}").andExpect(status().isNoContent());
        when(pushSender.send(any(), any())).thenThrow(new IllegalStateException("broken")).thenReturn(PushSender.Result.SENT);

        job.sendDueReminders(AT_SIX);

        verify(pushSender, times(2)).send(any(), any());
    }

    @Test
    void aSharedBrowserRemindsOnlyTheStudentWhoTurnedItOnLast() throws Exception {
        turnOn(true, true, true);
        User omar = newStudent();

        find(omar).andExpect(status().isNoContent());
        send(omar, post("/api/reminders/device/remove").content("{\"endpoint\":\"" + endpoint + "\"}"));
        find(sara).andExpect(status().isOk());

        save(omar, endpoint, "UTC", "{\"studyBlocks\":true,\"reviews\":true,\"exams\":true,\"remindAt\":\"08:00\"}")
            .andExpect(status().isNoContent());

        assertThat(deviceRepository.findAll()).singleElement()
            .satisfies(device -> assertThat(device.getUserId()).isEqualTo(omar.getId()));
        find(sara).andExpect(status().isNoContent());
    }

    @Test
    void refusesUnknownPushServicesTimeZonesAndMissingTimes() throws Exception {
        String settings = "{\"studyBlocks\":true,\"reviews\":true,\"exams\":true,\"remindAt\":\"18:00\"}";

        save(sara, "https://internal.example.com/a", "UTC", settings).andExpect(status().isBadRequest());
        save(sara, endpoint, "Mars/Olympus", settings).andExpect(status().isBadRequest());
        save(sara, endpoint, "UTC", "{\"studyBlocks\":true,\"reviews\":true,\"exams\":true}").andExpect(status().isBadRequest());

        assertThat(deviceRepository.findAll()).isEmpty();
    }

    @Test
    void cannotBeTurnedOnWhenTheServerHasNoKeys() throws Exception {
        when(pushSender.isConfigured()).thenReturn(false);

        save(sara, endpoint, "UTC", "{\"studyBlocks\":true,\"reviews\":true,\"exams\":true,\"remindAt\":\"18:00\"}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("not set up")));
    }
}
