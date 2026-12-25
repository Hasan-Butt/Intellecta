package com.intellecta.intellecta_backend.reminder;

import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.StudyPlanBlock;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.StudyPlanRepository;
import com.intellecta.intellecta_backend.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** Writes the day's reminder from the study plan, the review queue and the exam dates. */
@Component
@RequiredArgsConstructor
public class ReminderWriter {

    private static final Set<Long> EXAM_NOTICE_DAYS = Set.of(0L, 1L, 3L, 7L);
    /** Push services accept about 4 KB. */
    private static final int MAX_BODY_LENGTH = 900;

    private final CourseRepository courseRepository;
    private final ExamRepository examRepository;
    private final StudyPlanRepository studyPlanRepository;
    private final ReviewService reviewService;

    /** Empty when there is nothing to remind the student about on that day. */
    @Transactional(readOnly = true)
    public Optional<Reminder> write(ReminderDevice device, LocalDate today) {
        List<Course> courses = courseRepository.findByUserIdOrderByExamDateAsc(device.getUserId());
        List<String> lines = new ArrayList<>();
        if (device.isExams()) lines.addAll(examLines(device.getUserId(), courses, today));
        if (device.isStudyBlocks()) studyLine(device.getUserId(), courses, today).ifPresent(lines::add);
        boolean onlyReviews = lines.isEmpty();
        if (device.isReviews()) {
            long due = reviewService.countDue(device.getUserId(), today);
            if (due > 0) lines.add(due == 1 ? "1 review is due." : due + " reviews are due.");
        }
        if (lines.isEmpty()) return Optional.empty();
        String body = String.join("\n", lines);
        return Optional.of(new Reminder("Your study plan for today",
            body.length() <= MAX_BODY_LENGTH ? body : body.substring(0, MAX_BODY_LENGTH - 1) + "…",
            onlyReviews ? "/light-review" : "/schedule"));
    }

    private Optional<String> studyLine(Long userId, List<Course> courses, LocalDate today) {
        Map<Long, String> names = courses.stream().collect(Collectors.toMap(Course::getId, Course::getCourseName));
        String blocks = studyPlanRepository.findByUserId(userId).stream()
            .flatMap(plan -> plan.getBlocks().stream())
            .filter(block -> block.getDate().equals(today) && block.getMinutes() > 0 && names.containsKey(block.getCourseId()))
            .sorted(Comparator.comparingInt(StudyPlanBlock::getMinutes).reversed())
            .map(block -> names.get(block.getCourseId()) + " " + hours(block.getMinutes()))
            .collect(Collectors.joining(", "));
        return blocks.isEmpty() ? Optional.empty() : Optional.of("Study today: " + blocks + ".");
    }

    private static String hours(int minutes) {
        return minutes % 60 == 0 ? minutes / 60 + "h" : String.format(Locale.ROOT, "%.1fh", minutes / 60.0);
    }

    private List<String> examLines(Long userId, List<Course> courses, LocalDate today) {
        SortedMap<LocalDate, List<String>> upcoming = new TreeMap<>();
        Set<List<Object>> named = new HashSet<>();
        for (Exam exam : examRepository.findBySubjectUserIdAndExamDateGreaterThanEqual(userId, today)) {
            named.add(List.of(exam.getSubject().getId(), exam.getExamDate()));
            upcoming.computeIfAbsent(exam.getExamDate(), date -> new ArrayList<>())
                .add(exam.getSubject().getName() + " " + exam.getName());
        }
        for (Course course : courses) {
            LocalDate date = course.getExamDate();
            if (date == null || date.isBefore(today)) continue;
            // The same exam can be in both the schedule and the coverage tracker, where it has a name.
            if (course.getSubject() != null && named.contains(List.of(course.getSubject().getId(), date))) continue;
            upcoming.computeIfAbsent(date, d -> new ArrayList<>()).add(course.getCourseName() + " exam");
        }
        List<String> lines = new ArrayList<>();
        upcoming.forEach((date, exams) -> {
            long days = ChronoUnit.DAYS.between(today, date);
            if (!EXAM_NOTICE_DAYS.contains(days)) return;
            String when = days == 0 ? "today" : days == 1 ? "tomorrow" : "in " + days + " days";
            exams.forEach(exam -> lines.add(exam + " is " + when + "."));
        });
        return lines;
    }
}
