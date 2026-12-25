package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.VideoLectureResponse;
import com.intellecta.intellecta_backend.service.LectureProgressService;
import com.intellecta.intellecta_backend.service.VideoLectureService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VideoLectureControllerTest extends ControllerTestSupport {

    private static final String VALID_LECTURE = """
        {"title":"Trees","youtubeUrl":"https://youtu.be/abcdefghijk","topic":"DSA"}""";

    @Mock private VideoLectureService videoLectureService;
    @Mock private LectureProgressService lectureProgressService;
    @InjectMocks private VideoLectureController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
    }

    @Test
    void createRecordsTheAdminWhoAddedIt() throws Exception {
        AuthTestSupport.loginAsAdmin(9L);
        when(videoLectureService.createLecture(argThat(r -> r != null && "Trees".equals(r.getTitle())
            && "https://youtu.be/abcdefghijk".equals(r.getYoutubeUrl()) && "DSA".equals(r.getTopic())),
            eq("user9@example.com")))
            .thenReturn(VideoLectureResponse.builder().id(3L).title("Trees").published(false).build());

        mvc.perform(post("/api/admin/lectures").principal(caller())
                .contentType(MediaType.APPLICATION_JSON).content(VALID_LECTURE))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(3))
            .andExpect(jsonPath("$.published").value(false));
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/admin/lectures", "PUT, /api/admin/lectures/3"})
    void savingRejectsMissingFieldsAndNamesThem(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.title").value("Title is required"))
            .andExpect(jsonPath("$.fields.youtubeUrl").value("YouTube URL is required"));

        verifyNoInteractions(videoLectureService);
    }

    @Test
    void updateTargetsTheLectureInThePath() throws Exception {
        when(videoLectureService.updateLecture(eq(3L), argThat(r -> r != null && "Trees".equals(r.getTitle()))))
            .thenReturn(VideoLectureResponse.builder().id(3L).title("Trees").build());

        mvc.perform(put("/api/admin/lectures/3").contentType(MediaType.APPLICATION_JSON).content(VALID_LECTURE))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Trees"));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/admin/lectures/3")).andExpect(status().isNoContent());

        verify(videoLectureService).deleteLecture(3L);
    }

    @Test
    void publishStateIsToggled() throws Exception {
        when(videoLectureService.togglePublished(3L))
            .thenReturn(VideoLectureResponse.builder().id(3L).published(true).build());

        mvc.perform(patch("/api/admin/lectures/3/toggle-publish"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.published").value(true));
    }

    @Test
    void adminListIncludesDrafts() throws Exception {
        when(videoLectureService.getAllLecturesAdmin())
            .thenReturn(List.of(VideoLectureResponse.builder().title("Draft").published(false).build()));

        mvc.perform(get("/api/admin/lectures"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Draft"));

        verify(videoLectureService, never()).getAllLecturesStudent();
    }

    @Test
    void studentListUsesPublishedLecturesOnly() throws Exception {
        when(videoLectureService.getAllLecturesStudent())
            .thenReturn(List.of(VideoLectureResponse.builder().title("Trees").published(true).build()));

        mvc.perform(get("/api/lectures"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Trees"));

        verify(videoLectureService, never()).getAllLecturesAdmin();
    }

    @Test
    void oneLectureIsReturned() throws Exception {
        when(videoLectureService.getLectureById(3L))
            .thenReturn(VideoLectureResponse.builder().id(3L).youtubeVideoId("abcdefghijk").build());

        mvc.perform(get("/api/lectures/3"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.youtubeVideoId").value("abcdefghijk"));
    }

    @ParameterizedTest
    @CsvSource({"'{\"progressPct\":45}', 45", "{}, 0"})
    void progressIsSavedForTheCaller(String body, int expectedPct) throws Exception {
        AuthTestSupport.loginAsStudent(1L);

        mvc.perform(post("/api/lectures/3/progress").principal(caller())
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());

        verify(lectureProgressService).upsertProgress(3L, expectedPct, "user1@example.com");
    }

    @Test
    void progressMapIsNotMistakenForALectureId() throws Exception {
        AuthTestSupport.loginAsStudent(1L);
        when(lectureProgressService.getProgressMap("user1@example.com")).thenReturn(Map.of(3L, 45));

        mvc.perform(get("/api/lectures/progress").principal(caller()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$['3']").value(45));

        verifyNoInteractions(videoLectureService);
    }

    private static Authentication caller() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
