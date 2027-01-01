package com.intellecta.intellecta_backend.dto.response;

import com.intellecta.intellecta_backend.dto.PracticeQuizContent.Question;

import java.util.List;

public record PracticeQuizResponse(Long id, String title, List<Question> questions) {}
