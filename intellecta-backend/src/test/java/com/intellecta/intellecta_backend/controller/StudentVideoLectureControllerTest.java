package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.StudentVideoLectureResponse;
import com.intellecta.intellecta_backend.service.StudentVideoLectureService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentVideoLectureControllerTest extends ControllerTestSupport {

    private static final String EMAIL = "user1@example.com";

    @Mock private StudentVideoLectureService studentLectureService;
    @InjectMocks private StudentVideoLectureController controller;
    private MockMvc mvc;
    private Authentication student;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
        student = SecurityContextHolder.getContext().getAuthentication();
    }

    @Test
    void listReturnsTheCallersLectures() throws Exception {
        when(studentLectureService.getMyLectures(EMAIL))
            .thenReturn(List.of(StudentVideoLectureResponse.builder().id(3L).title("Trees").progressPct(40).build()));

        mvc.perform(get("/api/lectures/my").principal(student))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Trees"))
            .andExpect(jsonPath("$[0].progressPct").value(40))
            .andExpect(jsonPath("$[0].studentOwned").value(true));
    }

    @Test
    void createSavesTheLectureForTheCaller() throws Exception {
        when(studentLectureService.createLecture(argThat(r -> r != null && "Trees".equals(r.getTitle())
            && "https://youtu.be/abcdefghijk".equals(r.getYoutubeUrl())
            && "Slides".equals(r.getResourceLinks().get(0).getLabel())), eq(EMAIL)))
            .thenReturn(StudentVideoLectureResponse.builder().id(3L).youtubeVideoId("abcdefghijk").build());

        mvc.perform(post("/api/lectures/my").principal(student).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Trees","youtubeUrl":"https://youtu.be/abcdefghijk",
                 "resourceLinks":[{"label":"Slides","url":"https://example.com/s"}]}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(3))
            .andExpect(jsonPath("$.youtubeVideoId").value("abcdefghijk"));
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/lectures/my", "PUT, /api/lectures/my/3"})
    void savingRejectsMissingFieldsAndNamesThem(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).principal(student).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.title").value("Title is required"))
            .andExpect(jsonPath("$.fields.youtubeUrl").value("YouTube URL is required"));

        verifyNoInteractions(studentLectureService);
    }

    @Test
    void updatePassesTheCallerForTheOwnershipCheck() throws Exception {
        when(studentLectureService.updateLecture(eq(3L), argThat(r -> r != null && "Graphs".equals(r.getTitle())),
            eq(EMAIL)))
            .thenReturn(StudentVideoLectureResponse.builder().id(3L).title("Graphs").build());

        mvc.perform(put("/api/lectures/my/3").principal(student).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Graphs\",\"youtubeUrl\":\"https://youtu.be/abcdefghijk\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Graphs"));
    }

    @Test
    void deletePassesTheCallerForTheOwnershipCheck() throws Exception {
        mvc.perform(delete("/api/lectures/my/3").principal(student)).andExpect(status().isNoContent());

        verify(studentLectureService).deleteLecture(3L, EMAIL);
    }

    @ParameterizedTest
    @CsvSource({"'{\"progressPct\":45}', 45", "{}, 0"})
    void progressIsSavedForTheCaller(String body, int expectedPct) throws Exception {
        mvc.perform(post("/api/lectures/my/3/progress").principal(student)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());

        verify(studentLectureService).updateProgress(3L, expectedPct, EMAIL);
    }

    @Test
    void progressMapIsKeyedByLecture() throws Exception {
        when(studentLectureService.getProgressMap(EMAIL)).thenReturn(Map.of(3L, 45));

        mvc.perform(get("/api/lectures/my/progress").principal(student))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$['3']").value(45));
    }
}
