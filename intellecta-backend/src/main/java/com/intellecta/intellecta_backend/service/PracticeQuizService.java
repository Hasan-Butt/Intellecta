package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.PracticeQuizContent;
import com.intellecta.intellecta_backend.dto.PracticeQuizContent.Question;
import com.intellecta.intellecta_backend.dto.response.PracticeQuizResponse;
import com.intellecta.intellecta_backend.dto.response.PracticeQuizSummary;
import com.intellecta.intellecta_backend.model.PracticeQuestion;
import com.intellecta.intellecta_backend.model.PracticeQuiz;
import com.intellecta.intellecta_backend.repository.PracticeQuizRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class PracticeQuizService {

    private final PracticeQuizRepository practiceQuizRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<PracticeQuizSummary> list(Long userId) {
        return practiceQuizRepository.findSummaries(userId);
    }

    @Transactional(readOnly = true)
    public PracticeQuizResponse get(Long userId, Long quizId) {
        return toResponse(find(userId, quizId));
    }

    public PracticeQuizResponse save(Long userId, PracticeQuizContent content) {
        return toResponse(practiceQuizRepository.save(PracticeQuiz.builder()
            .user(userRepository.getReferenceById(userId))
            .title(content.title().strip())
            .createdAt(clock.instant())
            .questions(new ArrayList<>(content.questions().stream().map(PracticeQuizService::toEntity).toList()))
            .build()));
    }

    public void delete(Long userId, Long quizId) {
        practiceQuizRepository.delete(find(userId, quizId));
    }

    private PracticeQuiz find(Long userId, Long quizId) {
        return practiceQuizRepository.findByIdAndUserId(quizId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Practice quiz not found"));
    }

    private static PracticeQuestion toEntity(Question question) {
        return PracticeQuestion.builder()
            .text(question.text().strip())
            .options(new ArrayList<>(question.options()))
            .correctOptionIndex(question.correctOptionIndex())
            .explanation(question.explanation())
            .build();
    }

    private static PracticeQuizResponse toResponse(PracticeQuiz quiz) {
        return new PracticeQuizResponse(quiz.getId(), quiz.getTitle(), quiz.getQuestions().stream()
            .map(q -> new Question(q.getText(), List.copyOf(q.getOptions()), q.getCorrectOptionIndex(), q.getExplanation()))
            .toList());
    }
}
