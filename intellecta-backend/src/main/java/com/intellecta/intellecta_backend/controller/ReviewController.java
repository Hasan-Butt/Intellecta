package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.request.ReviewResultRequest;
import com.intellecta.intellecta_backend.dto.response.ReviewQueueResponse;
import com.intellecta.intellecta_backend.dto.response.ReviewResultResponse;
import com.intellecta.intellecta_backend.enums.ReviewItemType;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import com.intellecta.intellecta_backend.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** The signed-in student's spaced repetition queue. */
@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping
    public ReviewQueueResponse getQueue() {
        return reviewService.getQueue(SecurityUtils.getAuthenticatedUser().getId());
    }

    @PostMapping("/{type}/{id}")
    public ReviewResultResponse record(@PathVariable ReviewItemType type, @PathVariable Long id,
                                       @Valid @RequestBody ReviewResultRequest request) {
        return reviewService.record(type, id, request.remembered());
    }
}
