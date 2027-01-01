package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.ai.AiService;
import com.intellecta.intellecta_backend.ai.AiStatusResponse;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiService aiService;

    @GetMapping("/status")
    public AiStatusResponse status() {
        return aiService.status(SecurityUtils.getAuthenticatedUser().getId());
    }
}
