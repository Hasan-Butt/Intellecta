package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.QuizTopicRequest;
import com.intellecta.intellecta_backend.dto.request.TopicBulkSaveRequest;
import com.intellecta.intellecta_backend.dto.response.TopicResponse;
import com.intellecta.intellecta_backend.enums.TopicStatus;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizTopicServiceImplementationTest {

    @Mock private TopicRepository topicRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private ExamRepository examRepository;
    @InjectMocks private QuizTopicServiceImplementation service;

    private final Subject subject = Subject.builder().id(5L).name("Physics").build();
    private final Exam exam = Exam.builder().id(8L).name("Midterm").subject(subject).build();

    private Topic topic(long id) {
        return Topic.builder().id(id).title("Topic " + id).subject(subject).build();
    }

    private static QuizTopicRequest request(TopicStatus status, Long examId) {
        QuizTopicRequest request = new QuizTopicRequest();
        request.setName("Waves");
        request.setDescription("Chapter 3");
        request.setStatus(status);
        request.setExamId(examId);
        return request;
    }

    private static TopicBulkSaveRequest.TopicStatusUpdate update(long id, String status) {
        TopicBulkSaveRequest.TopicStatusUpdate update = new TopicBulkSaveRequest.TopicStatusUpdate();
        update.setId(id);
        update.setStatus(status);
        return update;
    }

    @Test
    void createUsesTheRequestNameAsTitleAndLinksTheExam() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subject));
        when(examRepository.findById(8L)).thenReturn(Optional.of(exam));
        when(topicRepository.save(any(Topic.class))).thenAnswer(call -> call.getArgument(0));

        TopicResponse response = service.createTopic(5L, request(TopicStatus.IN_PROGRESS, 8L));

        assertThat(response.getTitle()).isEqualTo("Waves");
        assertThat(response.getDescription()).isEqualTo("Chapter 3");
        assertThat(response.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(response.getSubjectId()).isEqualTo(5L);
        assertThat(response.getExamId()).isEqualTo(8L);
    }

    @Test
    void createDefaultsToNotStartedAndNoExam() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subject));
        when(topicRepository.save(any(Topic.class))).thenAnswer(call -> call.getArgument(0));

        TopicResponse response = service.createTopic(5L, request(null, null));

        assertThat(response.getStatus()).isEqualTo("NOT_STARTED");
        assertThat(response.getExamId()).isNull();
        verifyNoInteractions(examRepository);
    }

    @Test
    void createWithUnknownExamMakesAGeneralTopic() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(subject));
        when(examRepository.findById(8L)).thenReturn(Optional.empty());
        when(topicRepository.save(any(Topic.class))).thenAnswer(call -> call.getArgument(0));

        assertThat(service.createTopic(5L, request(null, 8L)).getExamId()).isNull();
    }

    @Test
    void createFailsForUnknownSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createTopic(5L, request(null, null)))
            .hasMessage("Subject not found with ID: 5");
        verify(topicRepository, never()).save(any());
    }

    @Test
    void listBySubjectKeepsTheRepositoryOrder() {
        when(topicRepository.findBySubjectIdOrderByIdAsc(5L)).thenReturn(List.of(topic(1L), topic(2L)));

        assertThat(service.getTopicsBySubject(5L)).extracting(TopicResponse::getId).containsExactly(1L, 2L);
    }

    @Test
    void listByExamReturnsTheExamsTopics() {
        Topic topic = topic(1L);
        topic.setExam(exam);
        when(topicRepository.findByExamIdOrderByIdAsc(8L)).thenReturn(List.of(topic));

        assertThat(service.getTopicsByExam(8L)).singleElement()
            .satisfies(response -> assertThat(response.getExamId()).isEqualTo(8L));
    }

    @Test
    void bulkUpdateAppliesValidUpdatesAndSkipsInvalidStatusesAndUnknownTopics() {
        Topic valid = topic(1L);
        Topic invalid = topic(2L);
        when(topicRepository.findById(1L)).thenReturn(Optional.of(valid));
        when(topicRepository.findById(2L)).thenReturn(Optional.of(invalid));
        when(topicRepository.findById(3L)).thenReturn(Optional.empty());
        TopicBulkSaveRequest request = new TopicBulkSaveRequest();
        request.setUpdates(List.of(update(2L, "FINISHED"), update(3L, "MASTERED"), update(1L, "MASTERED")));

        service.bulkUpdateStatuses(request);

        verify(topicRepository).saveAll(List.of(valid));
        assertThat(valid.getStatus()).isEqualTo(TopicStatus.MASTERED);
        assertThat(invalid.getStatus()).isEqualTo(TopicStatus.NOT_STARTED);
    }

    @Test
    void bulkUpdateWithOnlyInvalidStatusesSavesNothing() {
        when(topicRepository.findById(2L)).thenReturn(Optional.of(topic(2L)));
        TopicBulkSaveRequest request = new TopicBulkSaveRequest();
        request.setUpdates(List.of(update(2L, "FINISHED")));

        service.bulkUpdateStatuses(request);

        verify(topicRepository, never()).saveAll(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void bulkUpdateWithoutUpdatesDoesNothing(List<TopicBulkSaveRequest.TopicStatusUpdate> updates) {
        TopicBulkSaveRequest request = new TopicBulkSaveRequest();
        request.setUpdates(updates);

        service.bulkUpdateStatuses(request);

        verifyNoInteractions(topicRepository);
    }

    @Test
    void deleteRemovesTheTopicById() {
        service.deleteTopic(1L);

        verify(topicRepository).deleteById(1L);
    }
}
