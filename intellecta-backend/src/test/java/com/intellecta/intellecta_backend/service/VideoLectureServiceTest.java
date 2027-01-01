package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.ResourceLinkDto;
import com.intellecta.intellecta_backend.dto.request.VideoLectureRequest;
import com.intellecta.intellecta_backend.dto.response.VideoLectureResponse;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.model.VideoLecture;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.repository.VideoLectureRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoLectureServiceTest {

    private static final String ADMIN_EMAIL = "admin@example.com";
    private static final String VIDEO_ID = "dQw4w9WgXcQ";

    @Mock private VideoLectureRepository videoLectureRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;
    @InjectMocks private VideoLectureService service;

    private final User admin = student(9L);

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

    private VideoLecture storedLecture() {
        VideoLecture lecture = VideoLecture.builder().id(7L).title("Trees").youtubeUrl("https://youtu.be/aaaaaaaaaaa")
            .youtubeVideoId("aaaaaaaaaaa").orderIndex(2).build();
        when(videoLectureRepository.findById(7L)).thenReturn(Optional.of(lecture));
        return lecture;
    }

    private void saveReturnsItsArgument() {
        when(videoLectureRepository.save(any(VideoLecture.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void createPublishesTheLectureAndAnnouncesIt() {
        when(userRepository.findByEmail(ADMIN_EMAIL)).thenReturn(admin);
        saveReturnsItsArgument();

        VideoLectureResponse response =
            service.createLecture(request("https://www.youtube.com/watch?v=" + VIDEO_ID), ADMIN_EMAIL);

        ArgumentCaptor<VideoLecture> saved = ArgumentCaptor.forClass(VideoLecture.class);
        verify(videoLectureRepository).save(saved.capture());
        assertThat(saved.getValue().getAdmin()).isSameAs(admin);
        assertThat(response.getTitle()).isEqualTo("Graphs");
        assertThat(response.getDescription()).isEqualTo("Breadth-first search");
        assertThat(response.getYoutubeUrl()).isEqualTo("https://www.youtube.com/watch?v=" + VIDEO_ID);
        assertThat(response.getYoutubeVideoId()).isEqualTo(VIDEO_ID);
        assertThat(response.getTopic()).isEqualTo("DSA");
        assertThat(response.getOrderIndex()).isEqualTo(4);
        assertThat(response.isPublished()).isTrue();
        assertThat(response.getResourceLinks()).extracting(ResourceLinkDto::getLabel).containsExactly("Slides");
        verify(notificationService).sendNotification(
            anyString(), contains("Graphs"), eq("LECTURE"), eq("/lectures"), isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s",
        "https://youtu.be/dQw4w9WgXcQ?si=abc",
        "https://www.youtube.com/embed/dQw4w9WgXcQ",
        "https://m.youtube.com/shorts/dQw4w9WgXcQ"
    })
    void createExtractsTheVideoIdFromEveryUrlForm(String url) {
        when(userRepository.findByEmail(ADMIN_EMAIL)).thenReturn(admin);
        saveReturnsItsArgument();

        assertThat(service.createLecture(request(url), ADMIN_EMAIL).getYoutubeVideoId()).isEqualTo(VIDEO_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://vimeo.com/123456789", "https://youtu.be/short", "not a url"})
    void createRejectsUrlsWithoutAYoutubeVideo(String url) {
        when(userRepository.findByEmail(ADMIN_EMAIL)).thenReturn(admin);

        assertThatThrownBy(() -> service.createLecture(request(url), ADMIN_EMAIL))
            .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid YouTube URL: " + url);
        verifyNoInteractions(videoLectureRepository, notificationService);
    }

    @Test
    void createDefaultsOrderAndLinks() {
        when(userRepository.findByEmail(ADMIN_EMAIL)).thenReturn(admin);
        saveReturnsItsArgument();
        VideoLectureRequest request = request("https://youtu.be/" + VIDEO_ID);
        request.setOrderIndex(null);
        request.setResourceLinks(null);

        VideoLectureResponse response = service.createLecture(request, ADMIN_EMAIL);

        assertThat(response.getOrderIndex()).isZero();
        assertThat(response.getResourceLinks()).isEmpty();
    }

    @Test
    void createSucceedsEvenIfTheNotificationFails() {
        when(userRepository.findByEmail(ADMIN_EMAIL)).thenReturn(admin);
        saveReturnsItsArgument();
        when(notificationService.sendNotification(any(), any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("notifications down"));

        assertThat(service.createLecture(request("https://youtu.be/" + VIDEO_ID), ADMIN_EMAIL).getTitle())
            .isEqualTo("Graphs");
    }

    @Test
    void createFailsForUnknownAdmin() {
        assertThatThrownBy(() -> service.createLecture(request("https://youtu.be/" + VIDEO_ID), ADMIN_EMAIL))
            .hasMessage("Admin not found");
        verifyNoInteractions(videoLectureRepository);
    }

    @Test
    void updateReplacesTheContentAndTheVideoId() {
        VideoLecture lecture = storedLecture();
        saveReturnsItsArgument();

        VideoLectureResponse response = service.updateLecture(7L, request("https://youtu.be/" + VIDEO_ID));

        verify(videoLectureRepository).save(lecture);
        assertThat(response.getId()).isEqualTo(7L);
        assertThat(response.getTitle()).isEqualTo("Graphs");
        assertThat(response.getDescription()).isEqualTo("Breadth-first search");
        assertThat(response.getYoutubeUrl()).isEqualTo("https://youtu.be/" + VIDEO_ID);
        assertThat(response.getYoutubeVideoId()).isEqualTo(VIDEO_ID);
        assertThat(response.getTopic()).isEqualTo("DSA");
        assertThat(response.getOrderIndex()).isEqualTo(4);
        assertThat(response.getResourceLinks()).hasSize(1);
    }

    @Test
    void updateKeepsTheOrderButClearsLinksWhenOmitted() {
        VideoLecture lecture = storedLecture();
        lecture.setResourceLinks(List.of(new ResourceLinkDto("Old", "https://example.com/old")));
        saveReturnsItsArgument();
        VideoLectureRequest request = request("https://youtu.be/" + VIDEO_ID);
        request.setOrderIndex(null);
        request.setResourceLinks(null);

        VideoLectureResponse response = service.updateLecture(7L, request);

        assertThat(response.getOrderIndex()).isEqualTo(2);
        assertThat(response.getResourceLinks()).isEmpty();
    }

    @Test
    void updateWithAnInvalidUrlLeavesTheLectureUnchanged() {
        VideoLecture lecture = storedLecture();

        assertThatThrownBy(() -> service.updateLecture(7L, request("https://vimeo.com/1")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(lecture.getTitle()).isEqualTo("Trees");
        assertThat(lecture.getYoutubeVideoId()).isEqualTo("aaaaaaaaaaa");
        verify(videoLectureRepository, never()).save(any());
    }

    @Test
    void updateFailsForUnknownLecture() {
        when(videoLectureRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateLecture(7L, request("https://youtu.be/" + VIDEO_ID)))
            .hasMessage("Lecture not found: 7");
    }

    @Test
    void deleteRemovesTheLecture() {
        when(videoLectureRepository.existsById(7L)).thenReturn(true);

        service.deleteLecture(7L);

        verify(videoLectureRepository).deleteById(7L);
    }

    @Test
    void deleteFailsForUnknownLecture() {
        when(videoLectureRepository.existsById(7L)).thenReturn(false);

        assertThatThrownBy(() -> service.deleteLecture(7L)).hasMessage("Lecture not found: 7");
        verify(videoLectureRepository, never()).deleteById(any());
    }

    @Test
    void togglePublishedSwitchesBetweenDraftAndPublished() {
        VideoLecture lecture = storedLecture();
        saveReturnsItsArgument();

        assertThat(service.togglePublished(7L).isPublished()).isFalse();
        assertThat(lecture.isPublished()).isFalse();
        assertThat(service.togglePublished(7L).isPublished()).isTrue();
    }

    @Test
    void togglePublishedFailsForUnknownLecture() {
        when(videoLectureRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.togglePublished(7L)).hasMessage("Lecture not found: 7");
    }

    @Test
    void adminListIncludesDraftsWhileTheStudentListDoesNot() {
        VideoLecture draft = VideoLecture.builder().id(1L).published(false).build();
        VideoLecture published = VideoLecture.builder().id(2L).build();
        when(videoLectureRepository.findAllByOrderByOrderIndexAsc()).thenReturn(List.of(draft, published));
        when(videoLectureRepository.findAllByPublishedTrueOrderByOrderIndexAsc()).thenReturn(List.of(published));

        assertThat(service.getAllLecturesAdmin()).extracting(VideoLectureResponse::getId).containsExactly(1L, 2L);
        assertThat(service.getAllLecturesStudent()).extracting(VideoLectureResponse::getId).containsExactly(2L);
    }

    @Test
    void getReturnsTheLecture() {
        storedLecture().setResourceLinks(null);

        VideoLectureResponse response = service.getLectureById(7L);

        assertThat(response.getTitle()).isEqualTo("Trees");
        assertThat(response.getResourceLinks()).isEmpty();
    }

    @Test
    void getFailsForUnknownLecture() {
        when(videoLectureRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getLectureById(7L)).hasMessage("Lecture not found: 7");
    }
}
