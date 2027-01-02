package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.TimeZones;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Knows which day it is for a user. The server's own day is a different one for part of every day. */
@Component
@RequiredArgsConstructor
public class UserCalendar {

    private final UserRepository userRepository;
    private final Clock clock;

    /** UTC until the user's browser has reported its time zone. */
    public ZoneId zone(User user) {
        return TimeZones.orUtc(user.getTimeZone());
    }

    public ZoneId zone(Long userId) {
        return TimeZones.orUtc(userRepository.findById(userId).map(User::getTimeZone).orElse(null));
    }

    public LocalDate today(User user) {
        return today(zone(user));
    }

    public LocalDate today(Long userId) {
        return today(zone(userId));
    }

    public LocalDate today(ZoneId zone) {
        return LocalDate.now(clock.withZone(zone));
    }
}
