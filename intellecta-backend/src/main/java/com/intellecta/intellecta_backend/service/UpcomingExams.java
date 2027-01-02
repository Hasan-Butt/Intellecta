package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/** Finds the exams ahead, whether they were entered in the coverage tracker or in the schedule. */
@Component
@RequiredArgsConstructor
public class UpcomingExams {

    private final ExamRepository examRepository;
    private final CourseRepository courseRepository;

    public record UpcomingExam(String name, LocalDate date) {}

    /** The next exam of each subject that has one, by subject id. */
    public Map<Long, UpcomingExam> nextBySubject(Long userId, LocalDate today) {
        Map<Long, UpcomingExam> next = new HashMap<>();
        for (Exam exam : examRepository.findBySubjectUserIdAndExamDateGreaterThanEqual(userId, today)) {
            next.merge(exam.getSubject().getId(), toUpcoming(exam), UpcomingExams::earlier);
        }
        for (Course course : courseRepository.findByUserIdOrderByExamDateAsc(userId)) {
            LocalDate date = course.getExamDate();
            if (course.getSubject() == null || date == null || date.isBefore(today)) continue;
            next.merge(course.getSubject().getId(), new UpcomingExam(course.getCourseName() + " exam", date),
                UpcomingExams::earlier);
        }
        return next;
    }

    /** A topic linked to an exam counts towards that exam; any other topic counts towards the subject's next one. */
    public UpcomingExam nextFor(Topic topic, Map<Long, UpcomingExam> nextBySubject, LocalDate today) {
        Exam own = topic.getExam();
        if (own == null) return nextBySubject.get(topic.getSubject().getId());
        return own.getExamDate().isBefore(today) ? null : toUpcoming(own);
    }

    private static UpcomingExam toUpcoming(Exam exam) {
        return new UpcomingExam(exam.getSubject().getName() + " " + exam.getName(), exam.getExamDate());
    }

    private static UpcomingExam earlier(UpcomingExam a, UpcomingExam b) {
        return b.date().isBefore(a.date()) ? b : a;
    }
}
