package com.intellecta.intellecta_backend.service;

import java.time.LocalDateTime;
import com.intellecta.intellecta_backend.support.TestClock;
import com.intellecta.intellecta_backend.dto.request.TopicBulkSaveRequest;
import com.intellecta.intellecta_backend.dto.request.TopicRequest;
import com.intellecta.intellecta_backend.dto.response.TopicResponse;
import com.intellecta.intellecta_backend.enums.TopicStatus;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsAdmin;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsStudent;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TopicServiceImplTest {

    @Mock private TopicRepository topicRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private ExamRepository examRepository;
    @Spy private UserCalendar userCalendar =
        new UserCalendar(null, new TestClock(LocalDateTime.of(2027, 3, 1, 12, 0)));
    @InjectMocks private TopicServiceImpl service;

    @BeforeEach
    void login() {
        loginAsStudent(1L);
    }

    @AfterEach
    void logout() {
        AuthTestSupport.logout();
    }

    private static Subject subjectOwnedBy(long userId) {
        return Subject.builder().id(5L).name("Physics").user(student(userId)).build();
    }

    private static Exam examOwnedBy(long userId) {
        return Exam.builder().id(8L).name("Midterm").subject(subjectOwnedBy(userId)).build();
    }

    private static Topic topicOwnedBy(long userId) {
        return Topic.builder().id(20L).title("Waves").subject(subjectOwnedBy(userId)).build();
    }

    private static TopicRequest request(String title, TopicStatus status, Long examId) {
        TopicRequest request = new TopicRequest();
        request.setTitle(title);
        request.setDescription("Chapter 3");
        request.setStatus(status);
        request.setExamId(examId);
        return request;
    }

    private static TopicBulkSaveRequest statusUpdates(TopicBulkSaveRequest.TopicStatusUpdate... updates) {
        TopicBulkSaveRequest request = new TopicBulkSaveRequest();
        request.setUpdates(List.of(updates));
        return request;
    }

    private static TopicBulkSaveRequest.TopicStatusUpdate update(long id, String status) {
        TopicBulkSaveRequest.TopicStatusUpdate update = new TopicBulkSaveRequest.TopicStatusUpdate();
        update.setId(id);
        update.setStatus(status);
        return update;
    }

    @Test
    void createLinksTheTopicToItsSubjectAndExam() {
        Subject subject = subjectOwnedBy(1L);
        Exam exam = examOwnedBy(1L);
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subject));
        when(examRepository.findById(8L)).thenReturn(Optional.of(exam));
        when(topicRepository.save(any(Topic.class))).thenAnswer(call -> call.getArgument(0));

        TopicResponse response = service.createTopic(5L, request("Waves", TopicStatus.REVIEWED, 8L));

        ArgumentCaptor<Topic> saved = ArgumentCaptor.forClass(Topic.class);
        verify(topicRepository).save(saved.capture());
        assertThat(saved.getValue().getSubject()).isSameAs(subject);
        assertThat(saved.getValue().getExam()).isSameAs(exam);
        assertThat(response.getTitle()).isEqualTo("Waves");
        assertThat(response.getDescription()).isEqualTo("Chapter 3");
        assertThat(response.getStatus()).isEqualTo("REVIEWED");
        assertThat(response.getSubjectId()).isEqualTo(5L);
        assertThat(response.getExamId()).isEqualTo(8L);
    }

    @Test
    void createDefaultsToNotStartedAndNoExam() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subjectOwnedBy(1L)));
        when(topicRepository.save(any(Topic.class))).thenAnswer(call -> call.getArgument(0));

        TopicResponse response = service.createTopic(5L, request("Waves", null, null));

        assertThat(response.getStatus()).isEqualTo("NOT_STARTED");
        assertThat(response.getExamId()).isNull();
        verifyNoInteractions(examRepository);
    }

    @Test
    void createFailsForUnknownExam() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subjectOwnedBy(1L)));
        when(examRepository.findById(8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createTopic(5L, request("Waves", null, 8L)))
            .hasMessage("That exam no longer exists.");
        verify(topicRepository, never()).save(any());
    }

    @Test
    void createFailsForUnknownSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createTopic(5L, request("Waves", null, null))).hasMessage("Subject not found");
        verify(topicRepository, never()).save(any());
    }

    @Test
    void createRefusesAnotherUsersSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subjectOwnedBy(2L)));

        assertThatThrownBy(() -> service.createTopic(5L, request("Waves", null, null)))
            .isInstanceOf(AccessDeniedException.class);
        verify(topicRepository, never()).save(any());
    }

    @Test
    void createRefusesAnotherUsersExam() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subjectOwnedBy(1L)));
        when(examRepository.findById(8L)).thenReturn(Optional.of(examOwnedBy(2L)));

        assertThatThrownBy(() -> service.createTopic(5L, request("Waves", null, 8L)))
            .isInstanceOf(AccessDeniedException.class);
        verify(topicRepository, never()).save(any());
    }

    @Test
    void listBySubjectReturnsItsTopics() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subjectOwnedBy(1L)));
        when(topicRepository.findBySubjectIdOrderByIdAsc(5L)).thenReturn(List.of(topicOwnedBy(1L)));

        assertThat(service.getTopicsBySubject(5L)).singleElement().satisfies(topic -> {
            assertThat(topic.getId()).isEqualTo(20L);
            assertThat(topic.getSubjectId()).isEqualTo(5L);
            assertThat(topic.getExamId()).isNull();
        });
    }

    @Test
    void listBySubjectFailsForUnknownSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTopicsBySubject(5L)).hasMessage("Subject not found");
    }

    @Test
    void listBySubjectRefusesAnotherUsersSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subjectOwnedBy(2L)));

        assertThatThrownBy(() -> service.getTopicsBySubject(5L)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(topicRepository);
    }

    @Test
    void listByExamReturnsItsTopics() {
        Topic topic = topicOwnedBy(1L);
        topic.setExam(examOwnedBy(1L));
        when(examRepository.findById(8L)).thenReturn(Optional.of(topic.getExam()));
        when(topicRepository.findByExamIdOrderByIdAsc(8L)).thenReturn(List.of(topic));

        assertThat(service.getTopicsByExam(8L)).singleElement()
            .satisfies(response -> assertThat(response.getExamId()).isEqualTo(8L));
    }

    @Test
    void listByExamFailsForUnknownExam() {
        when(examRepository.findById(8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTopicsByExam(8L)).hasMessage("Exam not found");
    }

    @Test
    void listByExamRefusesAnotherUsersExam() {
        when(examRepository.findById(8L)).thenReturn(Optional.of(examOwnedBy(2L)));

        assertThatThrownBy(() -> service.getTopicsByExam(8L)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(topicRepository);
    }

    @ParameterizedTest
    @EnumSource(TopicStatus.class)
    void bulkUpdateSavesEveryStatus(TopicStatus status) {
        Topic topic = topicOwnedBy(1L);
        topic.setStatus(status == TopicStatus.NOT_STARTED ? TopicStatus.MASTERED : TopicStatus.NOT_STARTED);
        when(topicRepository.findById(20L)).thenReturn(Optional.of(topic));

        service.bulkUpdateStatuses(statusUpdates(update(20L, status.name())));

        assertThat(topic.getStatus()).isEqualTo(status);
        verify(topicRepository).save(topic);
    }

    @Test
    void bulkUpdateSkipsUnknownTopics() {
        Topic known = topicOwnedBy(1L);
        when(topicRepository.findById(99L)).thenReturn(Optional.empty());
        when(topicRepository.findById(20L)).thenReturn(Optional.of(known));

        service.bulkUpdateStatuses(statusUpdates(update(99L, "MASTERED"), update(20L, "MASTERED")));

        assertThat(known.getStatus()).isEqualTo(TopicStatus.MASTERED);
        verify(topicRepository).save(known);
    }

    @Test
    void bulkUpdateRejectsAnUnknownStatus() {
        Topic topic = topicOwnedBy(1L);
        when(topicRepository.findById(20L)).thenReturn(Optional.of(topic));

        assertThatThrownBy(() -> service.bulkUpdateStatuses(statusUpdates(update(20L, "FINISHED"))))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(topic.getStatus()).isEqualTo(TopicStatus.NOT_STARTED);
        verify(topicRepository, never()).save(any());
    }

    @Test
    void bulkUpdateRefusesAnotherUsersTopic() {
        Topic topic = topicOwnedBy(2L);
        when(topicRepository.findById(20L)).thenReturn(Optional.of(topic));

        assertThatThrownBy(() -> service.bulkUpdateStatuses(statusUpdates(update(20L, "MASTERED"))))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(topic.getStatus()).isEqualTo(TopicStatus.NOT_STARTED);
        verify(topicRepository, never()).save(any());
    }

    @Test
    void bulkUpdateWithoutUpdatesDoesNothing() {
        service.bulkUpdateStatuses(new TopicBulkSaveRequest());

        verifyNoInteractions(topicRepository);
    }

    @Test
    void deleteRemovesTheOwnersTopic() {
        Topic topic = topicOwnedBy(1L);
        when(topicRepository.findById(20L)).thenReturn(Optional.of(topic));

        service.deleteTopic(20L);

        verify(topicRepository).delete(topic);
    }

    @Test
    void deleteFailsForUnknownTopic() {
        when(topicRepository.findById(20L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteTopic(20L)).hasMessage("Topic not found");
    }

    @Test
    void deleteRefusesAnotherUsersTopic() {
        when(topicRepository.findById(20L)).thenReturn(Optional.of(topicOwnedBy(2L)));

        assertThatThrownBy(() -> service.deleteTopic(20L)).isInstanceOf(AccessDeniedException.class);
        verify(topicRepository, never()).delete(any());
    }

    @Test
    void adminMayDeleteAnyTopic() {
        loginAsAdmin(9L);
        Topic topic = topicOwnedBy(2L);
        when(topicRepository.findById(20L)).thenReturn(Optional.of(topic));

        service.deleteTopic(20L);

        verify(topicRepository).delete(topic);
    }
}
