package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.model.Notification;
import com.intellecta.intellecta_backend.service.NotificationService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationControllerTest extends ControllerTestSupport {

    @Mock private NotificationService notificationService;
    @InjectMocks private NotificationController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void listExposesTheReadFlagTheNavbarUses() throws Exception {
        when(notificationService.getNotificationsForUser(1L)).thenReturn(List.of(
            Notification.builder().id(3L).title("New Quiz").type("QUIZ").link("/quiz").isRead(true).build()));

        mvc.perform(get("/api/notifications/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("New Quiz"))
            .andExpect(jsonPath("$[0].link").value("/quiz"))
            .andExpect(jsonPath("$[0].read").value(true));
    }

    @Test
    void unreadCountIsWrappedInAnObject() throws Exception {
        when(notificationService.getUnreadCount(1L)).thenReturn(5L);

        mvc.perform(get("/api/notifications/user/1/unread-count"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.unreadCount").value(5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH", "PUT", "POST"})
    void oneNotificationCanBeMarkedRead(HttpMethod method) throws Exception {
        mvc.perform(request(method, "/api/notifications/3/read")).andExpect(status().isOk());

        verify(notificationService).markAsRead(3L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH", "PUT", "POST"})
    void allNotificationsCanBeMarkedRead(HttpMethod method) throws Exception {
        mvc.perform(request(method, "/api/notifications/user/1/read-all")).andExpect(status().isOk());

        verify(notificationService).markAllAsRead(1L);
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/notifications/user/2",
        "GET, /api/notifications/user/2/unread-count",
        "PATCH, /api/notifications/user/2/read-all"
    })
    void anotherStudentsNotificationsAreRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path)).andExpect(status().isUnauthorized());

        verifyNoInteractions(notificationService);
    }
}
