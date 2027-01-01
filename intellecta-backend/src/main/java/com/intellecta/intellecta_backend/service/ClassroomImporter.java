package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.ClassroomSyncResponse;
import com.intellecta.intellecta_backend.enums.ClassroomConnectionStatus;
import com.intellecta.intellecta_backend.exception.ClassroomException;
import com.intellecta.intellecta_backend.model.*;
import com.intellecta.intellecta_backend.repository.*;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.CourseWork;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.DueTime;
import com.intellecta.intellecta_backend.service.GoogleClassroomClient.GoogleCourse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Saves what was read from Google Classroom. A Google course becomes a scheduled
 * course with its subject, and coursework with a due date becomes an exam of that
 * subject, so both appear wherever hand-made ones do.
 */
@Service
@RequiredArgsConstructor
public class ClassroomImporter {

    private static final int MAX_NAME_LENGTH = 255;

    private final ClassroomConnectionRepository connectionRepository;
    private final ClassroomCourseLinkRepository courseLinkRepository;
    private final ClassroomDeadlineLinkRepository deadlineLinkRepository;
    private final CourseRepository courseRepository;
    private final ExamRepository examRepository;
    private final CourseSubjectLinker courseSubjectLinker;
    private final Clock clock;

    /** courseWork is null when Google refused access to that one course's work. */
    public record FetchedCourse(GoogleCourse course, List<CourseWork> courseWork) {}

    @Transactional
    public ClassroomSyncResponse importAll(Long userId, List<FetchedCourse> fetched, ZoneId zone) {
        // The student may have disconnected while Google was answering.
        ClassroomConnection connection = connectionRepository.lockByUserId(userId)
            .orElseThrow(ClassroomException::notConnected);
        Import run = new Import(connection.getUser(), zone);
        fetched.forEach(run::importCourse);

        Instant now = clock.instant();
        connection.setLastSyncedAt(now);
        connection.setStatus(ClassroomConnectionStatus.CONNECTED);
        int refused = (int) fetched.stream().filter(f -> f.courseWork() == null).count();
        return new ClassroomSyncResponse(run.coursesAdded, run.deadlinesAdded, run.deadlinesUpdated, refused, now);
    }

    private class Import {
        private final User user;
        private final ZoneId zone;
        private final LocalDate today;
        private final Map<String, ClassroomCourseLink> courseLinks;
        private final Map<String, ClassroomDeadlineLink> deadlineLinks;
        private final Set<Long> linkedCourseIds;
        private final Set<Long> linkedExamIds;
        private int coursesAdded;
        private int deadlinesAdded;
        private int deadlinesUpdated;

        Import(User user, ZoneId zone) {
            this.user = user;
            this.zone = zone;
            this.today = LocalDate.now(clock.withZone(zone));
            List<ClassroomCourseLink> courses = courseLinkRepository.findByUserId(user.getId());
            List<ClassroomDeadlineLink> deadlines = deadlineLinkRepository.findByUserId(user.getId());
            this.courseLinks = courses.stream()
                .collect(Collectors.toMap(ClassroomCourseLink::getGoogleCourseId, l -> l));
            this.deadlineLinks = deadlines.stream()
                .collect(Collectors.toMap(l -> key(l.getGoogleCourseId(), l.getGoogleWorkId()), l -> l));
            this.linkedCourseIds = courses.stream().map(ClassroomCourseLink::getCourseId).collect(Collectors.toSet());
            this.linkedExamIds = deadlines.stream().map(ClassroomDeadlineLink::getExamId).collect(Collectors.toSet());
        }

        void importCourse(FetchedCourse fetched) {
            ClassroomCourseLink link = courseLinks.get(fetched.course().id());
            if (link == null) link = linkCourse(fetched.course());

            Course course = courseRepository.findById(link.getCourseId()).orElse(null);
            // Deleted by the student, or its Google link is all that is left: respect that.
            if (course == null || course.getSubject() == null || fetched.courseWork() == null) return;

            for (CourseWork work : fetched.courseWork()) {
                if (work.dueDate() != null) importDeadline(fetched.course().id(), work, course.getSubject());
            }
            if (link.isManagesExamDate()) course.setExamDate(nextDeadline(fetched));
        }

        private ClassroomCourseLink linkCourse(GoogleCourse google) {
            String name = shortened(google.name(), "Untitled course");
            Course course = courseRepository.findByUserIdOrderByExamDateAsc(user.getId()).stream()
                .filter(c -> c.getCourseName().trim().equalsIgnoreCase(name) && !linkedCourseIds.contains(c.getId()))
                .findFirst().orElse(null);
            if (course == null) {
                course = courseRepository.save(Course.builder()
                    .user(user)
                    .courseName(name)
                    .subject(courseSubjectLinker.findOrCreateSubject(user, name))
                    .build());
                coursesAdded++;
            }
            linkedCourseIds.add(course.getId());
            return courseLinkRepository.save(ClassroomCourseLink.builder()
                .userId(user.getId())
                .googleCourseId(google.id())
                .courseId(course.getId())
                .managesExamDate(course.getExamDate() == null)
                .build());
        }

        private void importDeadline(String googleCourseId, CourseWork work, Subject subject) {
            LocalDate due = dueDate(work);
            ClassroomDeadlineLink link = deadlineLinks.get(key(googleCourseId, work.id()));
            if (link != null) {
                examRepository.findById(link.getExamId())
                    .filter(exam -> !exam.getExamDate().equals(due))
                    .ifPresent(exam -> {
                        exam.setExamDate(due);
                        deadlinesUpdated++;
                    });
                return;
            }
            if (due.isBefore(today)) return;

            String title = shortened(work.title(), "Untitled coursework");
            // Same name and date but not linked: left over from before a disconnect.
            Exam exam = examRepository.findBySubjectIdOrderByExamDateAsc(subject.getId()).stream()
                .filter(e -> e.getName().equalsIgnoreCase(title) && e.getExamDate().equals(due)
                    && !linkedExamIds.contains(e.getId()))
                .findFirst().orElse(null);
            if (exam == null) {
                exam = examRepository.save(Exam.builder().name(title).examDate(due).subject(subject).build());
                deadlinesAdded++;
            }
            linkedExamIds.add(exam.getId());
            deadlineLinkRepository.save(ClassroomDeadlineLink.builder()
                .userId(user.getId())
                .googleCourseId(googleCourseId)
                .googleWorkId(work.id())
                .examId(exam.getId())
                .build());
        }

        private LocalDate nextDeadline(FetchedCourse fetched) {
            return fetched.courseWork().stream()
                .filter(w -> w.dueDate() != null)
                .map(this::dueDate)
                .filter(d -> !d.isBefore(today))
                .min(Comparator.naturalOrder()).orElse(null);
        }

        /** Google gives the due date and time in UTC; the student expects the date on their own calendar. */
        private LocalDate dueDate(CourseWork work) {
            LocalDate date = LocalDate.of(work.dueDate().year(), work.dueDate().month(), work.dueDate().day());
            DueTime time = work.dueTime();
            if (time == null) return date;
            LocalDateTime utc = date.atTime(
                Objects.requireNonNullElse(time.hours(), 0), Objects.requireNonNullElse(time.minutes(), 0));
            return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDate();
        }
    }

    static ZoneId zoneOrUtc(String timeZone) {
        try {
            return timeZone == null ? ZoneOffset.UTC : ZoneId.of(timeZone);
        } catch (DateTimeException e) {
            return ZoneOffset.UTC;
        }
    }

    private static String key(String googleCourseId, String googleWorkId) {
        return googleCourseId + "/" + googleWorkId;
    }

    private static String shortened(String name, String fallback) {
        if (name == null || name.isBlank()) return fallback;
        String trimmed = name.trim();
        return trimmed.length() <= MAX_NAME_LENGTH ? trimmed : trimmed.substring(0, MAX_NAME_LENGTH - 1) + "…";
    }
}
