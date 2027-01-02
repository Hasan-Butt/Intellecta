package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.util.TimeZones;
import java.time.ZoneId;
import com.intellecta.intellecta_backend.dto.request.GeneratesSchedulerRequest;
import com.intellecta.intellecta_backend.dto.response.BehindCourse;
import com.intellecta.intellecta_backend.dto.response.GeneratesSchedulerResponse;
import com.intellecta.intellecta_backend.dto.response.ScheduleBlockResponse;
import com.intellecta.intellecta_backend.enums.CourseDifficulty;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.StudyPlan;
import com.intellecta.intellecta_backend.model.StudyPlanBlock;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.StudyPlanRepository;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ScheduleServiceImpl implements ScheduleService {

    private static final double MIN_HOURS_PER_DAY = 1;
    private static final double MAX_HOURS_PER_DAY = 16;
    /** Missing less than this in total is not worth a warning. */
    private static final int BEHIND_FROM_MINUTES = 30;

    private final CourseRepository courseRepository;
    private final StudyPlanRepository studyPlanRepository;
    private final StudySessionRepository studySessionRepository;
    private final UserCalendar userCalendar;

    @Override
    @Transactional
    public GeneratesSchedulerResponse generate(Long userId, GeneratesSchedulerRequest req) {
        List<Course> courses = courseRepository.findByUserIdOrderByExamDateAsc(userId);
        return planAndSave(userId, courses, req.getAvailableHoursPerDay(), Map.of(), userCalendar.today(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GeneratesSchedulerResponse> getPlan(Long userId) {
        LocalDate today = userCalendar.today(userId);
        return studyPlanRepository.findByUserId(userId).filter(plan -> !isOutdated(plan, today)).map(plan -> {
            List<Course> courses = courseRepository.findByUserIdOrderByExamDateAsc(userId);
            boolean ended = !today.isBefore(plan.getStartDate().plusDays(SchedulePlanner.DAYS));
            GeneratesSchedulerResponse response =
                toResponse(courses, plan.getHoursPerDay(), ended ? List.of() : plan.getBlocks(), today);
            addMissedStudyTime(response, courses, plan.getHoursPerDay(), missedMinutes(plan, courses, today));
            return response;
        });
    }

    @Override
    @Transactional
    public GeneratesSchedulerResponse reschedule(Long userId, GeneratesSchedulerRequest req) {
        LocalDate today = userCalendar.today(userId);
        List<Course> courses = courseRepository.findByUserIdOrderByExamDateAsc(userId);
        Map<Long, Integer> missed = studyPlanRepository.findByUserId(userId)
            .filter(plan -> !isOutdated(plan, today))
            .map(plan -> missedMinutes(plan, courses, today))
            .orElse(Map.of());
        if (missed.isEmpty()) throw new IllegalStateException("You are not behind your plan, so there is nothing to reschedule.");
        return planAndSave(userId, courses, req.getAvailableHoursPerDay(), missed, today);
    }

    private GeneratesSchedulerResponse planAndSave(Long userId, List<Course> courses, double requestedHours,
                                                   Map<Long, Integer> missed, LocalDate today) {
        double hoursPerDay = Math.max(MIN_HOURS_PER_DAY, Math.min(MAX_HOURS_PER_DAY, requestedHours));
        SchedulePlanner.Result result = SchedulePlanner.plan(courses, hoursPerDay, missed, today);

        StudyPlan plan = studyPlanRepository.findByUserId(userId)
            .orElseGet(() -> StudyPlan.builder().userId(userId).build());
        plan.setStartDate(today);
        plan.setHoursPerDay(hoursPerDay);
        plan.getBlocks().clear();
        plan.getBlocks().addAll(result.blocks());
        studyPlanRepository.save(plan);

        GeneratesSchedulerResponse response = toResponse(courses, hoursPerDay, result.blocks(), today);
        response.setUnplannedHours(toHours(result.unplannedMinutes()));
        return response;
    }

    // ── Falling behind ──────────────────────────────────────────────────────

    /** A plan nobody followed for over a week says nothing about this week. */
    private static boolean isOutdated(StudyPlan plan, LocalDate today) {
        return today.isAfter(plan.getStartDate().plusDays(2L * SchedulePlanner.DAYS));
    }

    /**
     * Planned study time of the past days that focus sessions did not cover, by course id. Extra
     * time on any day of the plan makes up for it. Empty when the student is on track.
     */
    private Map<Long, Integer> missedMinutes(StudyPlan plan, List<Course> courses, LocalDate today) {
        ZoneId zone = userCalendar.zone(plan.getUserId());
        List<StudySession> sessions = studySessionRepository
            .findCompletedByUserSince(plan.getUserId(), TimeZones.startOfDay(plan.getStartDate(), zone));
        Map<Long, Integer> missed = new LinkedHashMap<>();
        for (Course course : courses) {
            if (SchedulePlanner.isExamBefore(course, today)) continue;
            int plannedBefore = 0;
            int plannedToday = 0;
            for (StudyPlanBlock block : plan.getBlocks()) {
                if (!block.getCourseId().equals(course.getId())) continue;
                if (block.getDate().isBefore(today)) plannedBefore += block.getMinutes();
                else if (block.getDate().equals(today)) plannedToday += block.getMinutes();
            }
            long studiedBefore = 0;
            long studiedToday = 0;
            for (StudySession session : sessions) {
                if (!isAbout(session, course)) continue;
                long minutes = Math.max(0, session.getDurationMinutes());
                if (TimeZones.toLocal(session.getStartTime(), zone).toLocalDate().isBefore(today)) studiedBefore += minutes;
                else studiedToday += minutes;
            }
            long open = plannedBefore - studiedBefore - Math.max(0, studiedToday - plannedToday);
            if (open > 0) missed.put(course.getId(), (int) open);
        }
        int total = missed.values().stream().mapToInt(Integer::intValue).sum();
        return total < BEHIND_FROM_MINUTES ? Map.of() : missed;
    }

    /** Focus sessions store the name of the subject, not its id. */
    private static boolean isAbout(StudySession session, Course course) {
        String name = session.getSubject().strip();
        return name.equalsIgnoreCase(course.getCourseName().strip())
            || course.getSubject() != null && name.equalsIgnoreCase(course.getSubject().getName().strip());
    }

    private static void addMissedStudyTime(GeneratesSchedulerResponse response, List<Course> courses,
                                           double hoursPerDay, Map<Long, Integer> missed) {
        if (missed.isEmpty()) return;
        response.setBehind(courses.stream().filter(course -> missed.containsKey(course.getId()))
            .map(course -> new BehindCourse(course.getCourseName(), toHours(missed.get(course.getId()))))
            .toList());
        double missedHours = missed.values().stream().mapToInt(Integer::intValue).sum() / 60.0;
        double needed = hoursPerDay + missedHours / SchedulePlanner.DAYS;
        response.setCatchUpHoursPerDay(Math.min(MAX_HOURS_PER_DAY, Math.ceil(needed * 2) / 2));
    }

    // ── Response ────────────────────────────────────────────────────────────

    private static GeneratesSchedulerResponse toResponse(List<Course> courses, double hoursPerDay,
                                                         List<StudyPlanBlock> blocks, LocalDate today) {
        double totalRequired = 0;
        for (Course course : courses) {
            if (SchedulePlanner.isExamBefore(course, today)) continue;
            long studyDays = Math.max(1, Math.min(SchedulePlanner.DAYS, SchedulePlanner.daysUntilExam(course, today)));
            totalRequired += course.getPlannedHoursPerDay() * studyDays;
        }
        double totalAvailable = hoursPerDay * SchedulePlanner.DAYS;
        boolean feasible = totalAvailable >= totalRequired;

        Map<Long, Course> coursesById = courses.stream().collect(Collectors.toMap(Course::getId, course -> course));
        return GeneratesSchedulerResponse.builder()
            .feasible(feasible)
            .availableHoursPerDay(hoursPerDay)
            .totalRequiredHours(round(totalRequired))
            .totalAvailableHours(round(totalAvailable))
            .warningMessage(feasible ? null : String.format(
                "Warning: You have %.0f hours of material but only %.0f hours available over 7 days.",
                totalRequired, totalAvailable))
            .suggestions(feasible ? null : List.of(
                "Prioritize courses with nearest exam dates first.",
                "Increase daily study hours to at least " + String.format("%.1f", totalRequired / 7.0) + "h/day.",
                "Consider reducing planned coverage for lower-priority courses."))
            .blocks(blocks.stream()
                .filter(block -> coursesById.containsKey(block.getCourseId()))
                .map(block -> toBlock(block, coursesById.get(block.getCourseId()), today))
                .toList())
            .behind(List.of())
            .build();
    }

    private static ScheduleBlockResponse toBlock(StudyPlanBlock block, Course course, LocalDate today) {
        long daysUntilExam = SchedulePlanner.daysUntilExam(course, today);
        return ScheduleBlockResponse.builder()
            .courseName(course.getCourseName())
            .date(block.getDate())
            .dayLabel(block.getDate().getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH))
            .hoursAllocated(toHours(block.getMinutes()))
            .priority(resolvePriority(course.getDifficulty(), daysUntilExam))
            .daysUntilExam(daysUntilExam)
            .build();
    }

    private static double toHours(double minutes) {
        return round(minutes / 60);
    }

    private static double round(double hours) {
        return Math.round(hours * 10.0) / 10.0;
    }

    private static String resolvePriority(CourseDifficulty difficulty, long daysUntilExam) {
        if (daysUntilExam <= 7 || difficulty == CourseDifficulty.HARD)  return "HIGH";
        if (daysUntilExam <= 21 || difficulty == CourseDifficulty.MEDIUM) return "MEDIUM";
        return "LOW";
    }
}
