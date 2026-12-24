package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.PracticeQuizContent;
import com.intellecta.intellecta_backend.dto.request.PracticeQuizDraftRequest;
import com.intellecta.intellecta_backend.dto.response.PracticeQuizResponse;
import com.intellecta.intellecta_backend.dto.response.PracticeQuizSummary;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import com.intellecta.intellecta_backend.service.PracticeQuizDrafter;
import com.intellecta.intellecta_backend.service.PracticeQuizService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Practice quizzes always belong to the signed-in student. */
@RestController
@RequestMapping("/api/practice-quizzes")
@RequiredArgsConstructor
public class PracticeQuizController {

    private final PracticeQuizService practiceQuizService;
    private final PracticeQuizDrafter practiceQuizDrafter;

    @GetMapping
    public List<PracticeQuizSummary> list() {
        return practiceQuizService.list(currentUserId());
    }

    @GetMapping("/{id}")
    public PracticeQuizResponse get(@PathVariable Long id) {
        return practiceQuizService.get(currentUserId(), id);
    }

    /** Returns a draft and saves nothing. */
    @PostMapping("/draft")
    public PracticeQuizContent draft(@Valid @RequestBody PracticeQuizDraftRequest request) {
        return practiceQuizDrafter.draftFromNote(currentUserId(), request.noteId(), request.questionCount());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PracticeQuizResponse save(@Valid @RequestBody PracticeQuizContent content) {
        return practiceQuizService.save(currentUserId(), content);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        practiceQuizService.delete(currentUserId(), id);
    }

    private static Long currentUserId() {
        return SecurityUtils.getAuthenticatedUser().getId();
    }
}
