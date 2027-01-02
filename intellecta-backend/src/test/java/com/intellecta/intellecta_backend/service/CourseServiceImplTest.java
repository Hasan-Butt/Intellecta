package com.intellecta.intellecta_backend.service;

import org.mockito.Spy;
import com.intellecta.intellecta_backend.dto.request.CourseRequest;
import com.intellecta.intellecta_backend.dto.response.CourseResponse;
import com.intellecta.intellecta_backend.enums.CourseDifficulty;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.service.FrozenClock.TODAY;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, FrozenClock.class})
class CourseServiceImplTest {

    @Mock private CourseRepository courseRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseSubjectLinker courseSubjectLinker;
    @Spy private UserCalendar userCalendar = FrozenClock.calendar();
    @InjectMocks private CourseServiceImpl service;

    private CourseRequest request(double plannedHours) {
        CourseRequest request = new CourseRequest();
        request.setCourseName("Calculus");
        request.setExamDate(TODAY.plusDays(10));
        request.setDifficulty(CourseDifficulty.HARD);
        request.setPlannedHoursPerDay(plannedHours);
        return request;
    }

    private Course courseOwnedBy(long userId, LocalDate examDate) {
        return Course.builder().id(9L).courseName("Calculus").examDate(examDate).user(student(userId)).build();
    }

    @Test
    void addSavesTheCourseForTheUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));
        when(courseRepository.save(any(Course.class))).then(returnsFirstArg());
        when(courseSubjectLinker.findOrCreateSubject(any(), eq("Calculus"))).thenReturn(Subject.builder().id(4L).build());

        CourseResponse response = service.addCourse(1L, request(3.5));

        ArgumentCaptor<Course> saved = ArgumentCaptor.forClass(Course.class);
        verify(courseRepository).save(saved.capture());
        assertThat(saved.getValue().getUser().getId()).isEqualTo(1L);
        assertThat(response.getSubjectId()).isEqualTo(4L);
        assertThat(response.getCourseName()).isEqualTo("Calculus");
        assertThat(response.getDifficulty()).isEqualTo(CourseDifficulty.HARD);
        assertThat(response.getPlannedHoursPerDay()).isEqualTo(3.5);
        assertThat(response.getDaysUntilExam()).isEqualTo(10);
    }

    @Test
    void addDefaultsToTwoHoursPerDayWhenNoneArePlanned() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));
        when(courseRepository.save(any(Course.class))).then(returnsFirstArg());

        assertThat(service.addCourse(1L, request(0)).getPlannedHoursPerDay()).isEqualTo(2.0);
    }

    @Test
    void addFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addCourse(1L, request(2))).hasMessage("User not found: 1");
        verify(courseRepository, never()).save(any());
    }

    @Test
    void listCountsDownToEachExam() {
        when(courseRepository.findByUserIdOrderByExamDateAsc(1L)).thenReturn(List.of(
            courseOwnedBy(1L, TODAY),
            courseOwnedBy(1L, TODAY.plusDays(1)),
            courseOwnedBy(1L, null)));

        assertThat(service.getCourses(1L)).extracting(CourseResponse::getDaysUntilExam).containsExactly(0L, 1L, -1L);
    }

    @Test
    void deleteRemovesTheUsersOwnCourse() {
        Course course = courseOwnedBy(1L, TODAY);
        when(courseRepository.findById(9L)).thenReturn(Optional.of(course));

        service.deleteCourse(1L, 9L);

        verify(courseRepository).delete(course);
    }

    @Test
    void deleteRefusesAnotherUsersCourse() {
        when(courseRepository.findById(9L)).thenReturn(Optional.of(courseOwnedBy(2L, TODAY)));

        assertThatThrownBy(() -> service.deleteCourse(1L, 9L)).hasMessage("Forbidden");
        verify(courseRepository, never()).delete(any());
    }

    @Test
    void deleteFailsForUnknownCourse() {
        when(courseRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteCourse(1L, 9L)).hasMessage("Course not found: 9");
    }
}
