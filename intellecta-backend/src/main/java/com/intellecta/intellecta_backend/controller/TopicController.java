package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.request.TopicBulkCreateRequest;
import com.intellecta.intellecta_backend.dto.request.TopicBulkSaveRequest;
import com.intellecta.intellecta_backend.dto.request.TopicRequest;
import com.intellecta.intellecta_backend.dto.response.SyllabusResponse;
import com.intellecta.intellecta_backend.dto.response.TopicResponse;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import com.intellecta.intellecta_backend.service.SyllabusService;
import com.intellecta.intellecta_backend.service.TopicService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@RestController
@RequestMapping("/api/topics")
@RequiredArgsConstructor
public class TopicController {

    private final TopicService topicService;
    private final SyllabusService syllabusService;

    @PostMapping("/subject/{subjectId}")
    public ResponseEntity<TopicResponse> createTopic(
            @PathVariable Long subjectId,
            @Valid @RequestBody TopicRequest request) {
        return ResponseEntity.ok(topicService.createTopic(subjectId, request));
    }

    /** All of the topics are added, or none. */
    @PostMapping("/subject/{subjectId}/bulk")
    public ResponseEntity<List<TopicResponse>> createTopics(
            @PathVariable Long subjectId,
            @Valid @RequestBody TopicBulkCreateRequest request) {
        return ResponseEntity.ok(topicService.createTopics(subjectId, request));
    }

    /** Reads a course outline and suggests topics. The student confirms them through /bulk. */
    @PostMapping(value = "/subject/{subjectId}/suggestions", consumes = MediaType.APPLICATION_PDF_VALUE)
    public SyllabusResponse suggestTopics(@PathVariable Long subjectId, InputStream pdf) throws IOException {
        // One byte more than allowed is enough to see that the file is too large.
        return syllabusService.suggestTopics(SecurityUtils.getAuthenticatedUser().getId(), subjectId,
            pdf.readNBytes(SyllabusService.MAX_PDF_BYTES + 1));
    }

    @GetMapping("/subject/{subjectId}")
    public ResponseEntity<List<TopicResponse>> getTopics(@PathVariable Long subjectId) {
        return ResponseEntity.ok(topicService.getTopicsBySubject(subjectId));
    }

    // New endpoint — get only topics linked to a specific exam
    @GetMapping("/exam/{examId}")
    public ResponseEntity<List<TopicResponse>> getTopicsByExam(@PathVariable Long examId) {
        return ResponseEntity.ok(topicService.getTopicsByExam(examId));
    }

    @PutMapping("/bulk-status")
    public ResponseEntity<Void> bulkUpdateStatuses(@Valid @RequestBody TopicBulkSaveRequest request) {
        topicService.bulkUpdateStatuses(request);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{topicId}")
    public ResponseEntity<Void> deleteTopic(@PathVariable Long topicId) {
        topicService.deleteTopic(topicId);
        return ResponseEntity.noContent().build();
    }
}