package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gives every scheduled course a subject. The schedule stores courses, while the
 * coverage tracker's topics and exams belong to subjects, so without this link a
 * scheduled course is invisible to the tracker.
 */
@Service
@RequiredArgsConstructor
public class CourseSubjectLinker {

    static final String DEFAULT_SEMESTER = "Semester 1";
    static final String DEFAULT_COLOR = "#7c3aed";

    private final SubjectRepository subjectRepository;
    private final CourseRepository courseRepository;

    /** Reuses the user's subject of the same name, so existing topics and documents are kept. */
    @Transactional
    public Subject findOrCreateSubject(User user, String courseName) {
        String name = courseName.trim();
        return subjectRepository.findFirstByUserIdAndNameIgnoreCaseOrderByIdDesc(user.getId(), name)
            .orElseGet(() -> subjectRepository.save(Subject.builder()
                .name(name)
                .semester(latestSemester(user.getId()))
                .color(DEFAULT_COLOR)
                .user(user)
                .build()));
    }

    /** @return how many courses were linked */
    @Transactional
    public int linkCoursesWithoutSubject() {
        List<Course> unlinked = courseRepository.findBySubjectIsNull();
        for (Course course : unlinked) {
            course.setSubject(findOrCreateSubject(course.getUser(), course.getCourseName()));
        }
        courseRepository.saveAll(unlinked);
        return unlinked.size();
    }

    private String latestSemester(Long userId) {
        List<Subject> subjects = subjectRepository.findByUserIdOrderBySemesterAscNameAsc(userId);
        if (subjects.isEmpty()) return DEFAULT_SEMESTER;
        String latest = subjects.get(subjects.size() - 1).getSemester();
        return latest != null && !latest.isBlank() ? latest : DEFAULT_SEMESTER;
    }
}
