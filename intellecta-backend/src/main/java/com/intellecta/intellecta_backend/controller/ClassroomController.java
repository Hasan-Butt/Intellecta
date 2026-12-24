package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.request.ClassroomCallbackRequest;
import com.intellecta.intellecta_backend.dto.request.ClassroomSyncRequest;
import com.intellecta.intellecta_backend.dto.response.ClassroomStatusResponse;
import com.intellecta.intellecta_backend.dto.response.ClassroomSyncResponse;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import com.intellecta.intellecta_backend.service.ClassroomService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Always acts on the signed-in user, so there is no user id in the paths. */
@RestController
@RequestMapping("/api/classroom")
@RequiredArgsConstructor
public class ClassroomController {

    private final ClassroomService classroomService;

    @GetMapping("/status")
    public ResponseEntity<ClassroomStatusResponse> status() {
        return ResponseEntity.ok(classroomService.status(userId()));
    }

    @PostMapping("/connect")
    public ResponseEntity<Map<String, String>> connect() {
        return ResponseEntity.ok(Map.of("url", classroomService.startConnecting(userId())));
    }

    @PostMapping("/callback")
    public ResponseEntity<ClassroomStatusResponse> callback(@Valid @RequestBody ClassroomCallbackRequest request) {
        return ResponseEntity.ok(classroomService.finishConnecting(userId(), request.code(), request.state()));
    }

    @PostMapping("/sync")
    public ResponseEntity<ClassroomSyncResponse> sync(@RequestBody ClassroomSyncRequest request) {
        return ResponseEntity.ok(classroomService.sync(userId(), request.timeZone()));
    }

    @DeleteMapping
    public ResponseEntity<Void> disconnect() {
        classroomService.disconnect(userId());
        return ResponseEntity.noContent().build();
    }

    private static Long userId() {
        return SecurityUtils.getAuthenticatedUser().getId();
    }
}
