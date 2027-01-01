package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.ResourceLinkDto;
import com.intellecta.intellecta_backend.dto.request.VideoLectureRequest;
import com.intellecta.intellecta_backend.dto.response.StudentVideoLectureResponse;
import com.intellecta.intellecta_backend.model.StudentVideoLecture;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.StudentVideoLectureRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentVideoLectureServiceTest {

    private static final String EMAIL = "student1@example.com";
    private static final String VIDEO_ID = "dQw4w9WgXcQ";

    @Mock private StudentVideoLectureRepository studentLectureRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private StudentVideoLectureService service;

    private final User student = student(1L);

    private static VideoLectureRequest request(String youtubeUrl) {
        VideoLectureRequest request = new VideoLectureRequest();
        request.setTitle("Graphs");
        request.setDescription("Breadth-first search");
        request.setYoutubeUrl(youtubeUrl);
        request.setTopic("DSA");
        request.setOrderIndex(4);
        request.setResourceLinks(List.of(new ResourceLinkDto("Slides", "https://example.com/slides")));
        return request;
    }

    private void studentExists() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(student);
    }

    private StudentVideoLecture ownLecture(int progressPct) {
        studentExists();
        StudentVideoLecture lecture = StudentVideoLecture.builder().id(7L).student(student).title("Trees")
            .youtubeVideoId("aaaaaaaaaaa").orderIndex(2)
            .progressPct(progressPct).completed(progressPct >= 90).build();
        when(studentLectureRepository.findByIdAndStudent(7L, student)).thenReturn(Optional.of(lecture));
        return lecture;
    }

    private void saveReturnsItsArgument() {
        when(studentLectureRepository.save(any(StudentVideoLecture.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void createStoresAnUnwatchedLectureForTheStudent() {
        studentExists();
        saveReturnsItsArgument();

        StudentVideoLectureResponse response = service.createLecture(request("https://youtu.be/" + VIDEO_ID), EMAIL);

        ArgumentCaptor<StudentVideoLecture> saved = ArgumentCaptor.forClass(StudentVideoLecture.class);
        verify(studentLectureRepository).save(saved.capture());
        assertThat(saved.getValue().getStudent()).isSameAs(student);
        assertThat(response.getTitle()).isEqualTo("Graphs");
        assertThat(response.getDescription()).isEqualTo("Breadth-first search");
        assertThat(response.getYoutubeUrl()).isEqualTo("https://youtu.be/" + VIDEO_ID);
        assertThat(response.getYoutubeVideoId()).isEqualTo(VIDEO_ID);
        assertThat(response.getTopic()).isEqualTo("DSA");
        assertThat(response.getOrderIndex()).isEqualTo(4);
        assertThat(response.getResourceLinks()).extracting(ResourceLinkDto::getUrl)
            .containsExactly("https://example.com/slides");
        assertThat(response.isStudentOwned()).isTrue();
        assertThat(response.getProgressPct()).isZero();
        assertThat(response.isCompleted()).isFalse();
    }

    @Test
    void createDefaultsOrderAndLinks() {
        studentExists();
        saveReturnsItsArgument();
        VideoLectureRequest request = request("https://youtu.be/" + VIDEO_ID);
        request.setOrderIndex(null);
        request.setResourceLinks(null);

        StudentVideoLectureResponse response = service.createLecture(request, EMAIL);

        assertThat(response.getOrderIndex()).isZero();
        assertThat(response.getResourceLinks()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s",
        "https://youtu.be/dQw4w9WgXcQ?si=abc",
        "https://www.youtube.com/embed/dQw4w9WgXcQ",
        "https://m.youtube.com/shorts/dQw4w9WgXcQ"
    })
    void createExtractsTheVideoIdFromEveryUrlForm(String url) {
        studentExists();
        saveReturnsItsArgument();

        assertThat(service.createLecture(request(url), EMAIL).getYoutubeVideoId()).isEqualTo(VIDEO_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://vimeo.com/123456789", "https://youtu.be/short", "not a url"})
    void createRejectsUrlsWithoutAYoutubeVideo(String url) {
        studentExists();

        assertThatThrownBy(() -> service.createLecture(request(url), EMAIL))
            .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid YouTube URL: " + url);
        verifyNoInteractions(studentLectureRepository);
    }

    @Test
    void updateReplacesTheContentButKeepsTheProgress() {
        StudentVideoLecture lecture = ownLecture(60);
        saveReturnsItsArgument();

        StudentVideoLectureResponse response =
            service.updateLecture(7L, request("https://youtu.be/" + VIDEO_ID), EMAIL);

        verify(studentLectureRepository).save(lecture);
        assertThat(response.getTitle()).isEqualTo("Graphs");
        assertThat(response.getDescription()).isEqualTo("Breadth-first search");
        assertThat(response.getYoutubeUrl()).isEqualTo("https://youtu.be/" + VIDEO_ID);
        assertThat(response.getYoutubeVideoId()).isEqualTo(VIDEO_ID);
        assertThat(response.getTopic()).isEqualTo("DSA");
        assertThat(response.getOrderIndex()).isEqualTo(4);
        assertThat(response.getResourceLinks()).hasSize(1);
        assertThat(response.getProgressPct()).isEqualTo(60);
    }

    @Test
    void updateKeepsTheOrderButClearsLinksWhenOmitted() {
        ownLecture(0).setResourceLinks(List.of(new ResourceLinkDto("Old", "https://example.com/old")));
        saveReturnsItsArgument();
        VideoLectureRequest request = request("https://youtu.be/" + VIDEO_ID);
        request.setOrderIndex(null);
        request.setResourceLinks(null);

        StudentVideoLectureResponse response = service.updateLecture(7L, request, EMAIL);

        assertThat(response.getOrderIndex()).isEqualTo(2);
        assertThat(response.getResourceLinks()).isEmpty();
    }

    @Test
    void updateWithAnInvalidUrlLeavesTheLectureUnchanged() {
        StudentVideoLecture lecture = ownLecture(0);

        assertThatThrownBy(() -> service.updateLecture(7L, request("https://vimeo.com/1"), EMAIL))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(lecture.getTitle()).isEqualTo("Trees");
        verify(studentLectureRepository, never()).save(any());
    }

    @Test
    void deleteRemovesTheStudentsLecture() {
        StudentVideoLecture lecture = ownLecture(0);

        service.deleteLecture(7L, EMAIL);

        verify(studentLectureRepository).delete(lecture);
    }

    static Stream<Object> singleLectureOperations() {
        return Stream.of(
            named("update", (Consumer<StudentVideoLectureService>) s ->
                s.updateLecture(7L, request("https://youtu.be/" + VIDEO_ID), EMAIL)),
            named("delete", (Consumer<StudentVideoLectureService>) s -> s.deleteLecture(7L, EMAIL)),
            named("progress", (Consumer<StudentVideoLectureService>) s -> s.updateProgress(7L, 50, EMAIL)));
    }

    @ParameterizedTest
    @MethodSource("singleLectureOperations")
    void lecturesThatAreMissingOrOwnedByOthersAreRefused(Consumer<StudentVideoLectureService> operation) {
        studentExists();
        when(studentLectureRepository.findByIdAndStudent(7L, student)).thenReturn(Optional.empty());
        ThrowingCallable call = () -> operation.accept(service);

        assertThatThrownBy(call).hasMessage("Lecture not found or not owned by you: 7");
        verifyNoMoreInteractions(studentLectureRepository);
    }

    static Stream<Object> allOperations() {
        return Stream.concat(singleLectureOperations(), Stream.of(
            named("create", (Consumer<StudentVideoLectureService>) s ->
                s.createLecture(request("https://youtu.be/" + VIDEO_ID), EMAIL)),
            named("list", (Consumer<StudentVideoLectureService>) s -> s.getMyLectures(EMAIL)),
            named("progress map", (Consumer<StudentVideoLectureService>) s -> s.getProgressMap(EMAIL))));
    }

    @ParameterizedTest
    @MethodSource("allOperations")
    void everyOperationFailsForUnknownUser(Consumer<StudentVideoLectureService> operation) {
        ThrowingCallable call = () -> operation.accept(service);

        assertThatThrownBy(call).hasMessage("User not found: " + EMAIL);
        verifyNoInteractions(studentLectureRepository);
    }

    @Test
    void myLecturesKeepTheRepositoryOrder() {
        studentExists();
        when(studentLectureRepository.findAllByStudentOrderByOrderIndexAsc(student)).thenReturn(List.of(
            StudentVideoLecture.builder().id(8L).orderIndex(1).build(),
            StudentVideoLecture.builder().id(7L).orderIndex(2).resourceLinks(null).build()));

        List<StudentVideoLectureResponse> lectures = service.getMyLectures(EMAIL);

        assertThat(lectures).extracting(StudentVideoLectureResponse::getId).containsExactly(8L, 7L);
        assertThat(lectures.get(1).getResourceLinks()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"89, false", "90, true", "100, true"})
    void lectureCountsAsCompletedFromNinetyPercent(int pct, boolean completed) {
        StudentVideoLecture lecture = ownLecture(40);

        service.updateProgress(7L, pct, EMAIL);

        assertThat(lecture.getProgressPct()).isEqualTo(pct);
        assertThat(lecture.isCompleted()).isEqualTo(completed);
        verify(studentLectureRepository).save(lecture);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 50, 95})
    void rewindingNeverLowersProgressOrWritesToTheDatabase(int pct) {
        StudentVideoLecture lecture = ownLecture(95);

        service.updateProgress(7L, pct, EMAIL);

        assertThat(lecture.getProgressPct()).isEqualTo(95);
        assertThat(lecture.isCompleted()).isTrue();
        verify(studentLectureRepository, never()).save(any());
    }

    @Test
    void progressMapIsKeyedByLectureId() {
        studentExists();
        when(studentLectureRepository.findAllByStudentOrderByOrderIndexAsc(student)).thenReturn(List.of(
            StudentVideoLecture.builder().id(7L).progressPct(35).build(),
            StudentVideoLecture.builder().id(8L).build()));

        assertThat(service.getProgressMap(EMAIL)).containsExactlyInAnyOrderEntriesOf(Map.of(7L, 35, 8L, 0));
    }
}
