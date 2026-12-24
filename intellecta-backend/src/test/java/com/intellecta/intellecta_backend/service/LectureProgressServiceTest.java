package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.model.LectureProgress;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.model.VideoLecture;
import com.intellecta.intellecta_backend.repository.LectureProgressRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.repository.VideoLectureRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LectureProgressServiceTest {

    private static final String EMAIL = "student1@example.com";

    @Mock private LectureProgressRepository progressRepository;
    @Mock private UserRepository userRepository;
    @Mock private VideoLectureRepository lectureRepository;
    @InjectMocks private LectureProgressService service;

    private final User user = student(1L);

    private static VideoLecture lecture(long id) {
        return VideoLecture.builder().id(id).title("Lecture " + id).build();
    }

    private LectureProgress storedProgress(int pct, boolean completed) {
        VideoLecture lecture = lecture(7L);
        LectureProgress progress = LectureProgress.builder()
            .user(user).lecture(lecture).progressPct(pct).completed(completed).build();
        when(userRepository.findByEmail(EMAIL)).thenReturn(user);
        when(lectureRepository.findById(7L)).thenReturn(Optional.of(lecture));
        when(progressRepository.findByUserAndLecture(user, lecture)).thenReturn(Optional.of(progress));
        return progress;
    }

    @Test
    void firstProgressCreatesARecordForThatUserAndLecture() {
        VideoLecture lecture = lecture(7L);
        when(userRepository.findByEmail(EMAIL)).thenReturn(user);
        when(lectureRepository.findById(7L)).thenReturn(Optional.of(lecture));
        when(progressRepository.findByUserAndLecture(user, lecture)).thenReturn(Optional.empty());

        service.upsertProgress(7L, 35, EMAIL);

        ArgumentCaptor<LectureProgress> saved = ArgumentCaptor.forClass(LectureProgress.class);
        verify(progressRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getLecture()).isSameAs(lecture);
        assertThat(saved.getValue().getProgressPct()).isEqualTo(35);
        assertThat(saved.getValue().isCompleted()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"89, false", "90, true", "100, true"})
    void lectureCountsAsCompletedFromNinetyPercent(int pct, boolean completed) {
        LectureProgress progress = storedProgress(40, false);

        service.upsertProgress(7L, pct, EMAIL);

        assertThat(progress.getProgressPct()).isEqualTo(pct);
        assertThat(progress.isCompleted()).isEqualTo(completed);
        verify(progressRepository).save(progress);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 50, 95})
    void rewindingNeverLowersProgressOrWritesToTheDatabase(int pct) {
        LectureProgress progress = storedProgress(95, true);

        service.upsertProgress(7L, pct, EMAIL);

        assertThat(progress.getProgressPct()).isEqualTo(95);
        assertThat(progress.isCompleted()).isTrue();
        verify(progressRepository, never()).save(any());
    }

    @Test
    void savingFailsForUnknownUser() {
        assertThatThrownBy(() -> service.upsertProgress(7L, 50, EMAIL))
            .hasMessage("User not found: " + EMAIL);
        verify(progressRepository, never()).save(any());
    }

    @Test
    void savingFailsForUnknownLecture() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(user);
        when(lectureRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.upsertProgress(7L, 50, EMAIL)).hasMessage("Lecture not found: 7");
        verify(progressRepository, never()).save(any());
    }

    @Test
    void progressMapIsKeyedByLectureId() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(user);
        when(progressRepository.findAllByUser(user)).thenReturn(List.of(
            LectureProgress.builder().id(100L).lecture(lecture(7L)).progressPct(35).build(),
            LectureProgress.builder().id(101L).lecture(lecture(8L)).progressPct(90).build()));

        assertThat(service.getProgressMap(EMAIL)).containsExactlyInAnyOrderEntriesOf(Map.of(7L, 35, 8L, 90));
    }

    @Test
    void progressMapIsEmptyForUnknownUser() {
        assertThat(service.getProgressMap(EMAIL)).isEmpty();
        verify(progressRepository, never()).findAllByUser(any());
    }
}
