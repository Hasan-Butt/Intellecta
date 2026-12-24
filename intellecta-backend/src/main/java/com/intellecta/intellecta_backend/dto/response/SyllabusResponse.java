package com.intellecta.intellecta_backend.dto.response;

import com.intellecta.intellecta_backend.dto.TopicSuggestion;

import java.util.List;

/** alreadyTracked counts topics left out because the subject already has them. */
public record SyllabusResponse(List<TopicSuggestion> topics, int alreadyTracked) {}
