package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.TopicBulkCreateRequest;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import com.intellecta.intellecta_backend.security.SecurityUtils;

@Service
@RequiredArgsConstructor
public class TopicServiceImpl implements TopicService {

    private final TopicRepository topicRepository;
    private final SubjectRepository subjectRepository;
    private final ExamRepository examRepository;
    private final UserCalendar userCalendar;

    @Override
    public TopicResponse createTopic(Long subjectId, TopicRequest request) {
        Subject subject = subjectRepository.findById(subjectId)
            .orElseThrow(() -> new RuntimeException("Subject not found"));
        SecurityUtils.validateUser(subject.getUser().getId());

        Exam exam = null;
        if (request.getExamId() != null) {
            exam = examRepository.findById(request.getExamId())
                .orElseThrow(() -> new IllegalArgumentException("That exam no longer exists."));
            SecurityUtils.validateUser(exam.getSubject().getUser().getId());
            if (!exam.getSubject().getId().equals(subjectId)) {
                throw new IllegalArgumentException("That exam does not belong to this subject.");
            }
        }

        Topic topic = Topic.builder()
            .title(request.getTitle())
            .description(request.getDescription())
            .subject(subject)
            .exam(exam)
            .build();
        if (request.getStatus() != null) topic.changeStatus(request.getStatus(), userCalendar.today(subject.getUser()));

        return toResponse(topicRepository.save(topic));
    }

    @Override
    @Transactional
    public List<TopicResponse> createTopics(Long subjectId, TopicBulkCreateRequest request) {
        return request.topics().stream().map(topic -> {
            TopicRequest single = new TopicRequest();
            single.setTitle(topic.title().strip());
            single.setDescription(topic.description());
            single.setExamId(request.examId());
            return createTopic(subjectId, single);
        }).toList();
    }

    @Override
    public List<TopicResponse> getTopicsBySubject(Long subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
            .orElseThrow(() -> new RuntimeException("Subject not found"));
        SecurityUtils.validateUser(subject.getUser().getId());
        
        return topicRepository.findBySubjectIdOrderByIdAsc(subjectId)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    public List<TopicResponse> getTopicsByExam(Long examId) {
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new RuntimeException("Exam not found"));
        SecurityUtils.validateUser(exam.getSubject().getUser().getId());

        return topicRepository.findByExamIdOrderByIdAsc(examId)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional // one invalid update must not leave the others half saved
    public void bulkUpdateStatuses(TopicBulkSaveRequest request) {
        if (request.getUpdates() == null) return;
        for (TopicBulkSaveRequest.TopicStatusUpdate update : request.getUpdates()) {
            topicRepository.findById(update.getId()).ifPresent(topic -> {
                SecurityUtils.validateUser(topic.getSubject().getUser().getId());
                topic.changeStatus(TopicStatus.valueOf(update.getStatus()), userCalendar.today(topic.getSubject().getUser()));
                topicRepository.save(topic);
            });
        }
    }

    @Override
    public void deleteTopic(Long topicId) {
        Topic topic = topicRepository.findById(topicId)
            .orElseThrow(() -> new RuntimeException("Topic not found"));
        SecurityUtils.validateUser(topic.getSubject().getUser().getId());
        topicRepository.delete(topic);
    }

    private TopicResponse toResponse(Topic t) {
        return TopicResponse.builder()
            .id(t.getId())
            .title(t.getTitle())
            .description(t.getDescription())
            .status(t.getStatus().name())
            .subjectId(t.getSubject().getId())
            .examId(t.getExam() != null ? t.getExam().getId() : null)
            .build();
    }
}