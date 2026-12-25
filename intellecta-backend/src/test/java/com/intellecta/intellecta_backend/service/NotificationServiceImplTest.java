package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.model.Notification;
import com.intellecta.intellecta_backend.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock private NotificationRepository notificationRepository;
    @InjectMocks private NotificationServiceImpl service;

    private static Notification unread(long id) {
        return Notification.builder().id(id).title("Title").message("Message").type("SYSTEM").userId(1L).build();
    }

    @Test
    void sendStoresAnUnreadNotificationStampedNow() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(call -> call.getArgument(0));
        LocalDateTime before = LocalDateTime.now();

        Notification sent = service.sendNotification("New quiz", "Try it", "QUIZ", "/quiz", 1L);

        assertThat(sent.getTitle()).isEqualTo("New quiz");
        assertThat(sent.getMessage()).isEqualTo("Try it");
        assertThat(sent.getType()).isEqualTo("QUIZ");
        assertThat(sent.getLink()).isEqualTo("/quiz");
        assertThat(sent.getUserId()).isEqualTo(1L);
        assertThat(sent.isRead()).isFalse();
        assertThat(sent.getCreatedAt()).isBetween(before, LocalDateTime.now());
    }

    @Test
    void sendWithoutUserCreatesABroadcast() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(call -> call.getArgument(0));

        assertThat(service.sendNotification("New quiz", "Try it", "QUIZ", "/quiz", null).getUserId()).isNull();
    }

    @Test
    void listAndUnreadCountComeFromTheUsersQueries() {
        Notification newest = unread(2L);
        Notification oldest = unread(1L);
        when(notificationRepository.findNotificationsForUser(1L)).thenReturn(List.of(newest, oldest));
        when(notificationRepository.countUnreadForUser(1L)).thenReturn(2L);

        assertThat(service.getNotificationsForUser(1L)).containsExactly(newest, oldest);
        assertThat(service.getUnreadCount(1L)).isEqualTo(2);
    }

    @Test
    void markAsReadSavesTheNotificationAsRead() {
        Notification notification = unread(5L);
        when(notificationRepository.findById(5L)).thenReturn(Optional.of(notification));

        service.markAsRead(5L);

        assertThat(notification.isRead()).isTrue();
        verify(notificationRepository).save(notification);
    }

    @Test
    void markAsReadIgnoresUnknownNotification() {
        when(notificationRepository.findById(5L)).thenReturn(Optional.empty());

        service.markAsRead(5L);

        verify(notificationRepository, never()).save(any());
    }

    @Test
    void markAllAsReadUpdatesEveryNotificationOfTheUser() {
        List<Notification> notifications = List.of(unread(1L), unread(2L));
        when(notificationRepository.findNotificationsForUser(1L)).thenReturn(notifications);

        service.markAllAsRead(1L);

        assertThat(notifications).allMatch(Notification::isRead);
        verify(notificationRepository).saveAll(notifications);
    }
}
