package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.ExamRequest;
import com.intellecta.intellecta_backend.dto.response.ExamResponse;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

import com.intellecta.intellecta_backend.security.SecurityUtils;

@Service
@RequiredArgsConstructor
public class ExamServiceImpl implements ExamService {

    private final ExamRepository examRepository;
    private final SubjectRepository subjectRepository;
    private final TopicRepository topicRepository;
    private final UserCalendar userCalendar;

    @Override
    public ExamResponse createExam(ExamRequest request) {
        Subject subject = subjectRepository.findById(request.getSubjectId())
            .orElseThrow(() -> new RuntimeException("Subject not found"));
        SecurityUtils.validateUser(subject.getUser().getId());

        Exam exam = Exam.builder()
            .name(request.getName())
            .examDate(LocalDate.parse(request.getExamDate()))
            .subject(subject)
            .build();

        return toResponse(examRepository.save(exam));
    }

    @Override
    public List<ExamResponse> getExamsBySubject(Long subjectId) {
        Subject subject = subjectRepository.findById(subjectId)
            .orElseThrow(() -> new RuntimeException("Subject not found"));
        SecurityUtils.validateUser(subject.getUser().getId());

        return examRepository.findBySubjectIdOrderByExamDateAsc(subjectId)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    public ExamResponse updateExamDate(Long examId, String newDate) {
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new RuntimeException("Exam not found"));
        SecurityUtils.validateUser(exam.getSubject().getUser().getId());

        exam.setExamDate(LocalDate.parse(newDate));
        return toResponse(examRepository.save(exam));
    }

    @Override
    public void deleteExam(Long examId) {
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new RuntimeException("Exam not found"));
        SecurityUtils.validateUser(exam.getSubject().getUser().getId());

        if (topicRepository.existsByExamId(examId)) {
            throw new IllegalStateException("This exam still has topics linked to it. Remove them first.");
        }

        examRepository.delete(exam);
    }

    private ExamResponse toResponse(Exam exam) {
        long daysLeft = ChronoUnit.DAYS.between(userCalendar.today(exam.getSubject().getUser()), exam.getExamDate());
        return ExamResponse.builder()
            .id(exam.getId())
            .name(exam.getName())
            .examDate(exam.getExamDate().toString())
            .subjectId(exam.getSubject().getId())
            .subjectName(exam.getSubject().getName())
            .daysLeft(daysLeft)
            .build();
    }
}