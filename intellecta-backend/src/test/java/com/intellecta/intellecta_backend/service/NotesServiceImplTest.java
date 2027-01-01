package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.NoteRequest;
import com.intellecta.intellecta_backend.dto.response.NoteResponse;
import com.intellecta.intellecta_backend.enums.NoteCategory;
import com.intellecta.intellecta_backend.model.Notes;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.NotesRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Named.named;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotesServiceImplTest {

    @Mock private NotesRepository notesRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private NotesServiceImpl service;

    private static Notes noteOwnedBy(long userId) {
        return Notes.builder().id(5L).title("Waves").content("Old content").tags("physics,exam")
            .user(student(userId)).build();
    }

    private Notes storedNoteOwnedBy(long userId) {
        Notes note = noteOwnedBy(userId);
        when(notesRepository.findById(5L)).thenReturn(Optional.of(note));
        return note;
    }

    private void saveReturnsItsArgument() {
        when(notesRepository.save(any(Notes.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static NoteRequest fullRequest() {
        NoteRequest request = new NoteRequest();
        request.setTitle("Optics");
        request.setContent("Light bends");
        request.setCategory(NoteCategory.ADVANCED_PHYSICS);
        request.setSource("Chapter 4");
        request.setPinned(true);
        request.setSpecial(true);
        request.setFlaggedForReview(true);
        request.setTags(List.of("light", "lenses"));
        return request;
    }

    @Test
    void createStoresEveryFieldForTheUser() {
        User owner = student(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        saveReturnsItsArgument();

        NoteResponse response = service.createNote(1L, fullRequest());

        ArgumentCaptor<Notes> saved = ArgumentCaptor.forClass(Notes.class);
        verify(notesRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(owner);
        assertThat(saved.getValue().getTags()).isEqualTo("light,lenses");
        assertThat(response.getTitle()).isEqualTo("Optics");
        assertThat(response.getContent()).isEqualTo("Light bends");
        assertThat(response.getCategory()).isEqualTo(NoteCategory.ADVANCED_PHYSICS);
        assertThat(response.getSource()).isEqualTo("Chapter 4");
        assertThat(response.isPinned()).isTrue();
        assertThat(response.isSpecial()).isTrue();
        assertThat(response.isFlaggedForReview()).isTrue();
        assertThat(response.getTags()).containsExactly("light", "lenses");
    }

    @ParameterizedTest
    @NullAndEmptySource
    void createWithoutTagsReturnsAnEmptyTagList(List<String> tags) {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student(1L)));
        saveReturnsItsArgument();
        NoteRequest request = fullRequest();
        request.setTags(tags);

        assertThat(service.createNote(1L, request).getTags()).isEmpty();
    }

    @Test
    void createFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createNote(1L, fullRequest())).hasMessage("User not found");
        verify(notesRepository, never()).save(any());
    }

    @Test
    void listKeepsTheRepositoryOrder() {
        when(notesRepository.findByUserIdOrderByIsPinnedDescCreatedAtDesc(1L)).thenReturn(List.of(
            Notes.builder().id(9L).title("Pinned").isPinned(true).build(),
            Notes.builder().id(3L).title("Recent").build()));

        assertThat(service.getAllNotes(1L)).extracting(NoteResponse::getId).containsExactly(9L, 3L);
    }

    @Test
    void getReturnsTheOwnersNote() {
        Notes note = storedNoteOwnedBy(1L);
        LocalDateTime created = LocalDateTime.of(2026, 1, 10, 9, 0);
        note.setCreatedAt(created);
        note.setUpdatedAt(created.plusDays(2));

        NoteResponse response = service.getNoteById(1L, 5L);

        assertThat(response.getId()).isEqualTo(5L);
        assertThat(response.getTitle()).isEqualTo("Waves");
        assertThat(response.getTags()).containsExactly("physics", "exam");
        assertThat(response.getCreatedAt()).isEqualTo(created);
        assertThat(response.getUpdatedAt()).isEqualTo(created.plusDays(2));
    }

    @Test
    void updateReplacesEveryEditableField() {
        Notes note = storedNoteOwnedBy(1L);
        saveReturnsItsArgument();

        NoteResponse response = service.updateNote(1L, 5L, fullRequest());

        verify(notesRepository).save(note);
        assertThat(response.getId()).isEqualTo(5L);
        assertThat(response.getTitle()).isEqualTo("Optics");
        assertThat(response.getContent()).isEqualTo("Light bends");
        assertThat(response.getCategory()).isEqualTo(NoteCategory.ADVANCED_PHYSICS);
        assertThat(response.getSource()).isEqualTo("Chapter 4");
        assertThat(response.isPinned()).isTrue();
        assertThat(response.isSpecial()).isTrue();
        assertThat(response.isFlaggedForReview()).isTrue();
        assertThat(response.getTags()).containsExactly("light", "lenses");
        assertThat(note.getUser().getId()).isEqualTo(1L);
    }

    @Test
    void deleteRemovesTheOwnersNote() {
        Notes note = storedNoteOwnedBy(1L);

        service.deleteNote(1L, 5L);

        verify(notesRepository).delete(note);
    }

    @Test
    void flagForReviewTogglesOnlyTheReviewFlag() {
        storedNoteOwnedBy(1L);
        saveReturnsItsArgument();

        NoteResponse flagged = service.flagForReview(1L, 5L);
        NoteResponse unflagged = service.flagForReview(1L, 5L);

        assertThat(flagged.isFlaggedForReview()).isTrue();
        assertThat(flagged.isPinned()).isFalse();
        assertThat(unflagged.isFlaggedForReview()).isFalse();
    }

    @Test
    void togglePinTogglesOnlyThePin() {
        storedNoteOwnedBy(1L);
        saveReturnsItsArgument();

        NoteResponse pinned = service.togglePin(1L, 5L);
        NoteResponse unpinned = service.togglePin(1L, 5L);

        assertThat(pinned.isPinned()).isTrue();
        assertThat(pinned.isFlaggedForReview()).isFalse();
        assertThat(unpinned.isPinned()).isFalse();
    }

    static Stream<Object> singleNoteOperations() {
        return Stream.of(
            named("get", (Consumer<NotesServiceImpl>) s -> s.getNoteById(1L, 5L)),
            named("update", (Consumer<NotesServiceImpl>) s -> s.updateNote(1L, 5L, fullRequest())),
            named("delete", (Consumer<NotesServiceImpl>) s -> s.deleteNote(1L, 5L)),
            named("flag", (Consumer<NotesServiceImpl>) s -> s.flagForReview(1L, 5L)),
            named("pin", (Consumer<NotesServiceImpl>) s -> s.togglePin(1L, 5L)));
    }

    @ParameterizedTest
    @MethodSource("singleNoteOperations")
    void anotherUsersNoteIsRefusedAndLeftUntouched(Consumer<NotesServiceImpl> operation) {
        Notes note = storedNoteOwnedBy(2L);
        ThrowingCallable call = () -> operation.accept(service);

        assertThatThrownBy(call).hasMessage("Access denied");
        assertThat(note.getTitle()).isEqualTo("Waves");
        verifyNoMoreInteractions(notesRepository);
    }

    @ParameterizedTest
    @MethodSource("singleNoteOperations")
    void missingNoteIsReported(Consumer<NotesServiceImpl> operation) {
        when(notesRepository.findById(5L)).thenReturn(Optional.empty());
        ThrowingCallable call = () -> operation.accept(service);

        assertThatThrownBy(call).hasMessage("Note not found");
        verifyNoMoreInteractions(notesRepository);
    }

    @Test
    void searchCombinesKeywordAndTagWhenBothAreGiven() {
        when(notesRepository.searchByKeywordAndTag(1L, "wave", "exam")).thenReturn(List.of(noteOwnedBy(1L)));

        assertThat(service.searchNotes(1L, "wave", "exam")).extracting(NoteResponse::getId).containsExactly(5L);
        verifyNoMoreInteractions(notesRepository);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void searchUsesOnlyTheKeywordWhenTheTagIsBlank(String tag) {
        when(notesRepository.searchByKeyword(1L, "wave")).thenReturn(List.of(noteOwnedBy(1L)));

        assertThat(service.searchNotes(1L, "wave", tag)).extracting(NoteResponse::getId).containsExactly(5L);
        verifyNoMoreInteractions(notesRepository);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void searchUsesOnlyTheTagWhenTheKeywordIsBlank(String keyword) {
        when(notesRepository.findByTag(1L, "exam")).thenReturn(List.of(noteOwnedBy(1L)));

        assertThat(service.searchNotes(1L, keyword, "exam")).extracting(NoteResponse::getId).containsExactly(5L);
        verifyNoMoreInteractions(notesRepository);
    }

    @ParameterizedTest
    @CsvSource(value = {"null, null", "' ', ' '"}, nullValues = "null")
    void searchWithoutCriteriaReturnsAllNotes(String keyword, String tag) {
        when(notesRepository.findByUserIdOrderByIsPinnedDescCreatedAtDesc(1L)).thenReturn(List.of(noteOwnedBy(1L)));

        assertThat(service.searchNotes(1L, keyword, tag)).extracting(NoteResponse::getId).containsExactly(5L);
        verifyNoMoreInteractions(notesRepository);
    }

    @Test
    void reviewQueueContainsTheFlaggedNotes() {
        Notes flagged = noteOwnedBy(1L);
        flagged.setFlaggedForReview(true);
        when(notesRepository.findByUserIdAndFlaggedForReviewTrue(1L)).thenReturn(List.of(flagged));

        assertThat(service.getReviewQueue(1L)).singleElement().satisfies(note -> {
            assertThat(note.getId()).isEqualTo(5L);
            assertThat(note.isFlaggedForReview()).isTrue();
        });
    }
}
