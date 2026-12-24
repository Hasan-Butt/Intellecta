package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.enums.CourseDifficulty;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.StudyPlanBlock;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Splits the study time of the next seven days between courses: harder courses and nearer exams
 * get more. Missed study time is planned first, evenly over the days left before the exam.
 */
final class SchedulePlanner {

    static final int DAYS = 7;

    private static final int DAYS_WITHOUT_EXAM_DATE = 30;
    private static final int LAST_DAYS = 3;
    private static final double LAST_DAYS_BOOST = 1.5;
    /** Missed study time may take at most this part of a day, so that no other course is dropped. */
    private static final double MAX_CATCH_UP_SHARE = 0.5;
    /** Plans are shown in tenths of an hour. */
    private static final int MINUTES_STEP = 6;

    record Result(List<StudyPlanBlock> blocks, double unplannedMinutes) {}

    private SchedulePlanner() {}

    /** @param missedMinutes study time to catch up on, by course id */
    static Result plan(List<Course> courses, double hoursPerDay, Map<Long, Integer> missedMinutes, LocalDate today) {
        double minutesPerDay = hoursPerDay * 60;
        double unplanned = missedMinutes.values().stream().mapToInt(Integer::intValue).sum();
        List<StudyPlanBlock> blocks = new ArrayList<>();
        for (int i = 0; i < DAYS; i++) {
            LocalDate date = today.plusDays(i);
            List<Course> open = courses.stream().filter(course -> !isExamBefore(course, date)).toList();

            double catchUpTotal = open.stream().mapToDouble(c -> catchUpPerDay(c, missedMinutes, today)).sum();
            double scale = Math.min(1, minutesPerDay * MAX_CATCH_UP_SHARE / Math.max(1, catchUpTotal));
            double regularTime = minutesPerDay - catchUpTotal * scale;
            double totalWeight = open.stream().mapToDouble(course -> weight(course, today)).sum();
            unplanned -= catchUpTotal * scale;

            for (Course course : open) {
                double minutes = regularTime * weight(course, today) / totalWeight
                    + catchUpPerDay(course, missedMinutes, today) * scale;
                blocks.add(new StudyPlanBlock(course.getId(), date, (int) Math.round(minutes / MINUTES_STEP) * MINUTES_STEP));
            }
        }
        return new Result(blocks, Math.max(0, unplanned));
    }

    static boolean isExamBefore(Course course, LocalDate date) {
        return course.getExamDate() != null && course.getExamDate().isBefore(date);
    }

    static long daysUntilExam(Course course, LocalDate today) {
        return course.getExamDate() == null
            ? DAYS_WITHOUT_EXAM_DATE : Math.max(0, ChronoUnit.DAYS.between(today, course.getExamDate()));
    }

    private static double catchUpPerDay(Course course, Map<Long, Integer> missedMinutes, LocalDate today) {
        long studyDays = Math.min(DAYS, daysUntilExam(course, today) + 1);
        return missedMinutes.getOrDefault(course.getId(), 0) / (double) studyDays;
    }

    private static double weight(Course course, LocalDate today) {
        long days = daysUntilExam(course, today);
        double boost = days <= LAST_DAYS ? LAST_DAYS_BOOST : 1;
        return difficultyMultiplier(course.getDifficulty()) * boost / Math.max(1, days);
    }

    private static double difficultyMultiplier(CourseDifficulty difficulty) {
        if (difficulty == null) return 2.0;
        return switch (difficulty) {
            case EASY   -> 1.0;
            case MEDIUM -> 2.0;
            case HARD   -> 3.5;
        };
    }
}
