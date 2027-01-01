package com.intellecta.intellecta_backend.ai;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * The only way for the rest of the app to use AI. Call it outside a database transaction:
 * an answer can take a minute.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiService {

    private final AiProperties properties;
    private final List<AiProvider> providers;
    private final AiUsageRepository usageRepository;
    private final Clock clock;

    public AiStatusResponse status(Long userId) {
        int used = usageRepository.findByUserIdAndUsedOn(userId, LocalDate.now(clock)).map(AiUsage::getRequests).orElse(0);
        return new AiStatusResponse(properties.isConfigured(), Math.max(0, properties.dailyLimit() - used));
    }

    /** Counts towards the user's daily limit, unless the service could not be reached. */
    public <T> T generate(Long userId, AiRequest<T> request) {
        AiProvider provider = provider();
        LocalDate today = LocalDate.now(clock);
        countRequest(userId, today);
        try {
            return provider.generate(request);
        } catch (AiException e) {
            if (e.getStatus() == HttpStatus.BAD_GATEWAY) usageRepository.giveBackRequest(userId, today);
            throw e;
        }
    }

    private AiProvider provider() {
        if (!properties.isConfigured()) throw AiException.notConfigured();
        return providers.stream()
            .filter(provider -> provider.id().equalsIgnoreCase(properties.provider().trim()))
            .findFirst()
            .orElseThrow(() -> {
                log.error("AI_PROVIDER \"{}\" does not exist", properties.provider());
                return AiException.notConfigured();
            });
    }

    private void countRequest(Long userId, LocalDate today) {
        if (usageRepository.findByUserIdAndUsedOn(userId, today).isEmpty()) {
            try {
                usageRepository.saveAndFlush(new AiUsage(userId, today));
            } catch (DataIntegrityViolationException e) {
                log.debug("A parallel request already created today's AI usage row");
            }
        }
        if (usageRepository.countRequest(userId, today, properties.dailyLimit()) == 0) {
            throw AiException.limitReached(properties.dailyLimit());
        }
    }
}
