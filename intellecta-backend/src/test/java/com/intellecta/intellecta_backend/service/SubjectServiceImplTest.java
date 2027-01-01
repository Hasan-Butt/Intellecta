package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.SubjectRequest;
import com.intellecta.intellecta_backend.dto.response.SubjectResponse;
import com.intellecta.intellecta_backend.model.Document;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.DocumentRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubjectServiceImplTest {

    @Mock private SubjectRepository subjectRepository;
    @Mock private UserRepository userRepository;
    @Mock private DocumentRepository documentRepository;
    @Mock private CourseRepository courseRepository;
    @InjectMocks private SubjectServiceImpl service;

    private Subject physicsOwnedBy(long userId) {
        return Subject.builder().id(5L).name("Physics").semester("Semester 1").user(student(userId)).build();
    }

    @Test
    void createSavesTheSubjectForTheUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));
        when(subjectRepository.save(any(Subject.class))).thenAnswer(call -> call.getArgument(0));
        SubjectRequest request = new SubjectRequest();
        request.setName("Physics");
        request.setSemester("Semester 1");

        SubjectResponse response = service.createSubject(1L, request);

        assertThat(response.getName()).isEqualTo("Physics");
        assertThat(response.getSemester()).isEqualTo("Semester 1");
    }

    @Test
    void createFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createSubject(1L, new SubjectRequest()))
            .hasMessage("User not found");
        verify(subjectRepository, never()).save(any());
    }

    @Test
    void listIncludesTheNumberOfDocumentsPerSubject() {
        when(subjectRepository.findByUserIdOrderBySemesterAscNameAsc(1L)).thenReturn(List.of(physicsOwnedBy(1L)));
        when(documentRepository.findByUserIdAndSubjectOrderByUploadDateDesc(1L, "Physics"))
            .thenReturn(List.of(new Document(), new Document()));

        assertThat(service.getAllSubjects(1L)).singleElement()
            .satisfies(s -> assertThat(s.getDocumentCount()).isEqualTo(2));
    }

    @Test
    void deleteAlsoRemovesTheSubjectsDocuments() {
        Subject physics = physicsOwnedBy(1L);
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physics));

        service.deleteSubject(1L, 5L);

        verify(documentRepository).deleteByUserIdAndSubject(1L, "Physics");
        verify(subjectRepository).delete(physics);
    }

    @Test
    void deleteRefusesASubjectThatIsStillScheduled() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physicsOwnedBy(1L)));
        when(courseRepository.existsBySubjectId(5L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteSubject(1L, 5L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("study schedule");
        verify(subjectRepository, never()).delete(any());
        verify(documentRepository, never()).deleteByUserIdAndSubject(any(), any());
    }

    @Test
    void deleteRefusesAnotherUsersSubject() {
        when(subjectRepository.findById(5L)).thenReturn(Optional.of(physicsOwnedBy(2L)));

        assertThatThrownBy(() -> service.deleteSubject(1L, 5L)).hasMessage("Access denied");
        verify(subjectRepository, never()).delete(any());
    }
}
