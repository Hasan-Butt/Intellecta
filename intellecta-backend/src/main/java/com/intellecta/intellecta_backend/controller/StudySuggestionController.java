package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.StudySuggestionResponse;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import com.intellecta.intellecta_backend.service.StudySuggestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/study-suggestion")
@RequiredArgsConstructor
public class StudySuggestionController {

    private final StudySuggestionService studySuggestionService;

    @GetMapping
    public StudySuggestionResponse suggest() {
        return studySuggestionService.suggest(SecurityUtils.getAuthenticatedUser().getId());
    }
}
