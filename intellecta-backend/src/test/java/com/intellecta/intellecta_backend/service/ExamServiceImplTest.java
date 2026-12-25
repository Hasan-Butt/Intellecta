package com.intellecta.intellecta_backend.service;

import org.mockito.Spy;
import com.intellecta.intellecta_backend.dto.request.ExamRequest;
import com.intellecta.intellecta_backend.dto.response.ExamResponse;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.service.FrozenClock.TODAY;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsAdmin;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsStudent;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.logout;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, FrozenClock.class})
class ExamServiceImplTest {

    @Mock private ExamRepository examRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private TopicRepository topicRepository;
    @Spy private UserCalendar userCalendar = FrozenClock.calendar();
    @InjectMocks private ExamServiceImpl service;

    @BeforeEach
    void login() {
        loginAsStudent(1L);
    }

    @AfterEach
    void clearLogin() {
        logout();
    }

    private Subject physicsOwnedBy(long userId) {
        return Subject.builder().id(5L).name("Physics").user(student(userId)).build();
    }

    private Exam examOwnedBy(long userId) {
        return Exam.builder().id(7L).name("Midterm").examDate(TODAY.plusDays(3))
            .subject(physicsOwnedBy(userId)).build();
    }

    private ExamRequest request(String date) {
        ExamRequest request = new ExamRequest();
        request.setName("Midterm");
        request.setExamDate(date);
        request.setSubjectId(5L);
        return request;
    }

    @Test
    void createSavesTheExamUnderItsSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physicsOwnedBy(1L)));
        when(examRepository.save(any(Exam.class))).then(returnsFirstArg());
        String date = TODAY.plusDays(14).toString();

        ExamResponse response = service.createExam(request(date));

        assertThat(response.getName()).isEqualTo("Midterm");
        assertThat(response.getExamDate()).isEqualTo(date);
        assertThat(response.getDaysLeft()).isEqualTo(14);
        assertThat(response.getSubjectId()).isEqualTo(5L);
        assertThat(response.getSubjectName()).isEqualTo("Physics");
    }

    @Test
    void createFailsForUnknownSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createExam(request("2026-05-01"))).hasMessage("Subject not found");
    }

    @Test
    void createRefusesAnotherUsersSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physicsOwnedBy(2L)));

        assertThatThrownBy(() -> service.createExam(request("2026-05-01")))
            .isInstanceOf(AccessDeniedException.class);
        verify(examRepository, never()).save(any());
    }

    @Test
    void createRejectsAMalformedDate() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physicsOwnedBy(1L)));

        assertThatThrownBy(() -> service.createExam(request("01/05/2026")))
            .isInstanceOf(DateTimeParseException.class);
        verify(examRepository, never()).save(any());
    }

    @Test
    void listReturnsTheSubjectsExams() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physicsOwnedBy(1L)));
        when(examRepository.findBySubjectIdOrderByExamDateAsc(5L)).thenReturn(List.of(examOwnedBy(1L)));

        assertThat(service.getExamsBySubject(5L)).singleElement().satisfies(exam -> {
            assertThat(exam.getId()).isEqualTo(7L);
            assertThat(exam.getDaysLeft()).isEqualTo(3);
        });
    }

    @Test
    void listFailsForUnknownSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getExamsBySubject(5L)).hasMessage("Subject not found");
    }

    @Test
    void listRefusesAnotherUsersSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physicsOwnedBy(2L)));

        assertThatThrownBy(() -> service.getExamsBySubject(5L)).isInstanceOf(AccessDeniedException.class);
        verify(examRepository, never()).findBySubjectIdOrderByExamDateAsc(any());
    }

    @Test
    void updateMovesTheExam() {
        Exam exam = examOwnedBy(1L);
        LocalDate newDate = TODAY.plusDays(30);
        when(examRepository.findById(7L)).thenReturn(Optional.of(exam));
        when(examRepository.save(exam)).thenReturn(exam);

        ExamResponse response = service.updateExamDate(7L, newDate.toString());

        assertThat(exam.getExamDate()).isEqualTo(newDate);
        assertThat(response.getDaysLeft()).isEqualTo(30);
    }

    @Test
    void updateFailsForUnknownExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateExamDate(7L, "2026-05-01")).hasMessage("Exam not found");
    }

    @Test
    void updateRefusesAnotherUsersExam() {
        Exam exam = examOwnedBy(2L);
        LocalDate originalDate = exam.getExamDate();
        when(examRepository.findById(7L)).thenReturn(Optional.of(exam));

        assertThatThrownBy(() -> service.updateExamDate(7L, "2026-05-01")).isInstanceOf(AccessDeniedException.class);
        assertThat(exam.getExamDate()).isEqualTo(originalDate);
        verify(examRepository, never()).save(any());
    }

    @Test
    void deleteRemovesTheUsersOwnExam() {
        Exam exam = examOwnedBy(1L);
        when(examRepository.findById(7L)).thenReturn(Optional.of(exam));

        service.deleteExam(7L);

        verify(examRepository).delete(exam);
    }

    @Test
    void deleteRefusesAnExamThatStillHasTopics() {
        when(examRepository.findById(7L)).thenReturn(Optional.of(examOwnedBy(1L)));
        when(topicRepository.existsByExamId(7L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteExam(7L)).isInstanceOf(IllegalStateException.class);
        verify(examRepository, never()).delete(any());
    }

    @Test
    void deleteFailsForUnknownExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteExam(7L)).hasMessage("Exam not found");
    }

    @Test
    void deleteRefusesAnotherUsersExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.of(examOwnedBy(2L)));

        assertThatThrownBy(() -> service.deleteExam(7L)).isInstanceOf(AccessDeniedException.class);
        verify(examRepository, never()).delete(any());
    }

    @Test
    void adminsMayDeleteAnyExam() {
        loginAsAdmin(99L);
        Exam exam = examOwnedBy(2L);
        when(examRepository.findById(7L)).thenReturn(Optional.of(exam));

        service.deleteExam(7L);

        verify(examRepository).delete(exam);
    }
}
