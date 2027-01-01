package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseSubjectLinkerTest {

    @Mock private SubjectRepository subjectRepository;
    @Mock private CourseRepository courseRepository;
    @InjectMocks private CourseSubjectLinker linker;

    private final User user = student(1L);

    @Test
    void reusesTheSubjectWithTheSameName() {
        Subject physics = Subject.builder().id(5L).name("Physics").user(user).build();
        when(subjectRepository.findFirstByUserIdAndNameIgnoreCaseOrderByIdDesc(1L, "physics"))
            .thenReturn(Optional.of(physics));

        assertThat(linker.findOrCreateSubject(user, " physics ")).isSameAs(physics);
        verify(subjectRepository, never()).save(any());
    }

    @Test
    void createsAMissingSubjectInTheUsersLatestSemester() {
        when(subjectRepository.findFirstByUserIdAndNameIgnoreCaseOrderByIdDesc(1L, "Physics")).thenReturn(Optional.empty());
        when(subjectRepository.findByUserIdOrderBySemesterAscNameAsc(1L)).thenReturn(List.of(
            Subject.builder().semester("Semester 1").build(), Subject.builder().semester("Semester 3").build()));
        when(subjectRepository.save(any(Subject.class))).thenAnswer(call -> call.getArgument(0));

        Subject created = linker.findOrCreateSubject(user, "Physics");

        assertThat(created.getName()).isEqualTo("Physics");
        assertThat(created.getSemester()).isEqualTo("Semester 3");
        assertThat(created.getUser()).isSameAs(user);
    }

    @Test
    void usesTheDefaultSemesterForAUsersFirstSubject() {
        when(subjectRepository.findFirstByUserIdAndNameIgnoreCaseOrderByIdDesc(1L, "Physics")).thenReturn(Optional.empty());
        when(subjectRepository.findByUserIdOrderBySemesterAscNameAsc(1L)).thenReturn(List.of());
        when(subjectRepository.save(any(Subject.class))).thenAnswer(call -> call.getArgument(0));

        assertThat(linker.findOrCreateSubject(user, "Physics").getSemester()).isEqualTo("Semester 1");
    }

    @Test
    void linksOldCourses() {
        Subject physics = Subject.builder().id(5L).name("Physics").user(user).build();
        Course old = Course.builder().courseName("Physics").user(user).build();
        when(courseRepository.findBySubjectIsNull()).thenReturn(List.of(old));
        when(subjectRepository.findFirstByUserIdAndNameIgnoreCaseOrderByIdDesc(1L, "Physics"))
            .thenReturn(Optional.of(physics));

        assertThat(linker.linkCoursesWithoutSubject()).isEqualTo(1);
        assertThat(old.getSubject()).isSameAs(physics);
    }
}
