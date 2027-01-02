package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.GeneratesSchedulerRequest;
import com.intellecta.intellecta_backend.dto.response.GeneratesSchedulerResponse;

import java.util.Optional;

public interface ScheduleService {

    GeneratesSchedulerResponse generate(Long userId, GeneratesSchedulerRequest req);

    /** The saved plan, or nothing when there is none or it ended over a week ago. */
    Optional<GeneratesSchedulerResponse> getPlan(Long userId);

    /** Plans the next seven days again, including the study time that was missed. */
    GeneratesSchedulerResponse reschedule(Long userId, GeneratesSchedulerRequest req);
}
