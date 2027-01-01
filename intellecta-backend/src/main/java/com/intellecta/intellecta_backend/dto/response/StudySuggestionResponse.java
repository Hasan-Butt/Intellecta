package com.intellecta.intellecta_backend.dto.response;

import java.util.List;

/** topic is null when there is nothing to suggest; message then says why. */
public record StudySuggestionResponse(SuggestedTopic topic, String message) {

    /** review is true when the topic was already learned and only needs reviewing. */
    public record SuggestedTopic(Long id, String title, String subjectName, boolean review, List<String> reasons) {}
}
