package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.CelebrationsResponse;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import com.intellecta.intellecta_backend.service.CelebrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/{userId}/celebrations")
@RequiredArgsConstructor
public class CelebrationController {

    private final CelebrationService celebrationService;

    /** Returns everything not celebrated yet and marks it as celebrated. */
    @PostMapping("/claim")
    public CelebrationsResponse claim(@PathVariable Long userId) {
        SecurityUtils.validateUser(userId);
        return celebrationService.claim(userId);
    }
}
