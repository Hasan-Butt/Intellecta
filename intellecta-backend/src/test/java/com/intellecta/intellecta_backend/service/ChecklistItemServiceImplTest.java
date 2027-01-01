package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.ChecklistItemRequest;
import com.intellecta.intellecta_backend.dto.response.ChecklistItemResponse;
import com.intellecta.intellecta_backend.model.ChecklistItem;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Subject;
import com.intellecta.intellecta_backend.repository.ChecklistItemRepository;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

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

@ExtendWith(MockitoExtension.class)
class ChecklistItemServiceImplTest {

    @Mock private ChecklistItemRepository checklistItemRepository;
    @Mock private ExamRepository examRepository;
    @InjectMocks private ChecklistItemServiceImpl service;

    @BeforeEach
    void login() {
        loginAsStudent(1L);
    }

    @AfterEach
    void clearLogin() {
        logout();
    }

    private Exam examOwnedBy(long userId) {
        Subject subject = Subject.builder().id(5L).name("Physics").user(student(userId)).build();
        return Exam.builder().id(7L).name("Midterm").subject(subject).build();
    }

    private ChecklistItem itemOwnedBy(long userId, boolean done) {
        return ChecklistItem.builder().id(3L).description("Past papers").done(done).exam(examOwnedBy(userId)).build();
    }

    private ChecklistItemRequest request() {
        ChecklistItemRequest request = new ChecklistItemRequest();
        request.setDescription("Past papers");
        return request;
    }

    @Test
    void createAddsAnUncheckedItemToTheExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.of(examOwnedBy(1L)));
        when(checklistItemRepository.save(any(ChecklistItem.class))).then(returnsFirstArg());

        ChecklistItemResponse response = service.createItem(7L, request());

        assertThat(response.getDescription()).isEqualTo("Past papers");
        assertThat(response.isDone()).isFalse();
        assertThat(response.getExamId()).isEqualTo(7L);
    }

    @Test
    void createFailsForUnknownExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createItem(7L, request())).hasMessage("Exam not found");
    }

    @Test
    void createRefusesAnotherUsersExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.of(examOwnedBy(2L)));

        assertThatThrownBy(() -> service.createItem(7L, request())).isInstanceOf(AccessDeniedException.class);
        verify(checklistItemRepository, never()).save(any());
    }

    @Test
    void listReturnsTheExamsItems() {
        when(examRepository.findById(7L)).thenReturn(Optional.of(examOwnedBy(1L)));
        when(checklistItemRepository.findByExamIdOrderByIdAsc(7L))
            .thenReturn(List.of(itemOwnedBy(1L, false), itemOwnedBy(1L, true)));

        assertThat(service.getItemsByExam(7L)).extracting(ChecklistItemResponse::isDone).containsExactly(false, true);
    }

    @Test
    void listFailsForUnknownExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getItemsByExam(7L)).hasMessage("Exam not found");
    }

    @Test
    void listRefusesAnotherUsersExam() {
        when(examRepository.findById(7L)).thenReturn(Optional.of(examOwnedBy(2L)));

        assertThatThrownBy(() -> service.getItemsByExam(7L)).isInstanceOf(AccessDeniedException.class);
        verify(checklistItemRepository, never()).findByExamIdOrderByIdAsc(any());
    }

    @Test
    void toggleFlipsTheItemBothWays() {
        ChecklistItem item = itemOwnedBy(1L, false);
        when(checklistItemRepository.findById(3L)).thenReturn(Optional.of(item));
        when(checklistItemRepository.save(item)).thenReturn(item);

        assertThat(service.toggleDone(3L).isDone()).isTrue();
        assertThat(service.toggleDone(3L).isDone()).isFalse();
    }

    @Test
    void toggleFailsForUnknownItem() {
        when(checklistItemRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.toggleDone(3L)).hasMessage("Item not found");
    }

    @Test
    void toggleRefusesAnotherUsersItem() {
        ChecklistItem item = itemOwnedBy(2L, false);
        when(checklistItemRepository.findById(3L)).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.toggleDone(3L)).isInstanceOf(AccessDeniedException.class);
        assertThat(item.isDone()).isFalse();
        verify(checklistItemRepository, never()).save(any());
    }

    @Test
    void deleteRemovesTheUsersOwnItem() {
        ChecklistItem item = itemOwnedBy(1L, true);
        when(checklistItemRepository.findById(3L)).thenReturn(Optional.of(item));

        service.deleteItem(3L);

        verify(checklistItemRepository).delete(item);
    }

    @Test
    void deleteFailsForUnknownItem() {
        when(checklistItemRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteItem(3L)).hasMessage("Item not found");
    }

    @Test
    void deleteRefusesAnotherUsersItem() {
        when(checklistItemRepository.findById(3L)).thenReturn(Optional.of(itemOwnedBy(2L, true)));

        assertThatThrownBy(() -> service.deleteItem(3L)).isInstanceOf(AccessDeniedException.class);
        verify(checklistItemRepository, never()).delete(any());
    }
}
