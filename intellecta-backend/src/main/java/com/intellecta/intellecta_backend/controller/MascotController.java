package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.MascotResponse;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import com.intellecta.intellecta_backend.service.MascotService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mascot")
@RequiredArgsConstructor
public class MascotController {

    private final MascotService mascotService;

    @GetMapping
    public MascotResponse facts() {
        return mascotService.facts(SecurityUtils.getAuthenticatedUser().getId());
    }
}
