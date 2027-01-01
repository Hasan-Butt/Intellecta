package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.NoteResponse;
import com.intellecta.intellecta_backend.enums.NoteCategory;
import com.intellecta.intellecta_backend.service.NotesService;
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
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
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

class NotesControllerTest extends ControllerTestSupport {

    @Mock private NotesService notesService;
    @InjectMocks private NotesController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void createReturnsTheSavedNote() throws Exception {
        when(notesService.createNote(eq(1L), argThat(r -> r != null && "Joins".equals(r.getTitle())
            && r.getCategory() == NoteCategory.COMP_SCI && r.isPinned() && List.of("sql").equals(r.getTags()))))
            .thenReturn(NoteResponse.builder().id(7L).title("Joins").isPinned(true).build());

        mvc.perform(post("/api/notes/user/1").contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Joins","content":"...","category":"COMP_SCI","isPinned":true,"tags":["sql"]}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(7))
            .andExpect(jsonPath("$.isPinned").value(true));
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/notes/user/1", "PUT, /api/notes/user/1/7"})
    void savingRejectsAMissingTitle(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"x\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.title").exists());

        verifyNoInteractions(notesService);
    }

    @Test
    void listReturnsNotes() throws Exception {
        when(notesService.getAllNotes(1L)).thenReturn(List.of(NoteResponse.builder().title("Joins").build()));

        mvc.perform(get("/api/notes/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Joins"));
    }

    @Test
    void oneNoteIsReturned() throws Exception {
        when(notesService.getNoteById(1L, 7L))
            .thenReturn(NoteResponse.builder().id(7L).content("Inner and outer").build());

        mvc.perform(get("/api/notes/user/1/7"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").value("Inner and outer"));
    }

    @Test
    void updateTargetsTheNoteInThePath() throws Exception {
        when(notesService.updateNote(eq(1L), eq(7L), argThat(r -> r != null && "Indexes".equals(r.getTitle()))))
            .thenReturn(NoteResponse.builder().id(7L).title("Indexes").build());

        mvc.perform(put("/api/notes/user/1/7").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Indexes\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Indexes"));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/notes/user/1/7")).andExpect(status().isNoContent());

        verify(notesService).deleteNote(1L, 7L);
    }

    @Test
    void searchCombinesKeywordAndTag() throws Exception {
        when(notesService.searchNotes(1L, "join", "sql")).thenReturn(List.of(NoteResponse.builder().id(7L).build()));

        mvc.perform(get("/api/notes/user/1/search").param("q", "join").param("tag", "sql"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(7));
    }

    @Test
    void searchFiltersAreOptional() throws Exception {
        when(notesService.searchNotes(1L, null, null)).thenReturn(List.of(NoteResponse.builder().id(7L).build()));

        mvc.perform(get("/api/notes/user/1/search"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(7));
    }

    @Test
    void pinIsToggled() throws Exception {
        when(notesService.togglePin(1L, 7L)).thenReturn(NoteResponse.builder().id(7L).isPinned(true).build());

        mvc.perform(patch("/api/notes/user/1/7/pin"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.isPinned").value(true));
    }

    @Test
    void noteIsFlaggedForReview() throws Exception {
        when(notesService.flagForReview(1L, 7L))
            .thenReturn(NoteResponse.builder().id(7L).flaggedForReview(true).build());

        mvc.perform(patch("/api/notes/user/1/7/review"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.flaggedForReview").value(true));
    }

    @Test
    void reviewQueueIsNotMistakenForANoteId() throws Exception {
        when(notesService.getReviewQueue(1L)).thenReturn(List.of(NoteResponse.builder().id(7L).build()));

        mvc.perform(get("/api/notes/user/1/review-queue"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(7));
    }

    @ParameterizedTest
    @CsvSource({
        "POST, /api/notes/user/2",
        "GET, /api/notes/user/2",
        "GET, /api/notes/user/2/7",
        "PUT, /api/notes/user/2/7",
        "DELETE, /api/notes/user/2/7",
        "GET, /api/notes/user/2/search",
        "PATCH, /api/notes/user/2/7/pin",
        "PATCH, /api/notes/user/2/7/review",
        "GET, /api/notes/user/2/review-queue"
    })
    void anotherStudentsNotesAreRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(notesService);
    }
}
