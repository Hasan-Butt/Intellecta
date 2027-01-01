package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.DocumentResponse;
import com.intellecta.intellecta_backend.service.DocumentService;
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

import static org.hamcrest.Matchers.hasSize;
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

class DocumentControllerTest extends ControllerTestSupport {

    @Mock private DocumentService documentService;
    @InjectMocks private DocumentController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void registerPassesTheUploadedFilesDetails() throws Exception {
        when(documentService.registerDocument(1L, "https://utfs.io/f/abc", "notes.pdf", "pdf", 204800L,
            "Physics", "Semester 2"))
            .thenReturn(DocumentResponse.builder().id(6L).fileName("notes.pdf").subject("Physics").build());

        mvc.perform(post("/api/documents/register/user/1").contentType(MediaType.APPLICATION_JSON).content("""
                {"fileUrl":"https://utfs.io/f/abc","fileName":"notes.pdf","fileType":"pdf","fileSize":204800,
                 "subject":"Physics","semester":"Semester 2"}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(6))
            .andExpect(jsonPath("$.fileName").value("notes.pdf"));
    }

    @Test
    void registerFillsInDefaultsForOptionalDetails() throws Exception {
        when(documentService.registerDocument(1L, "https://utfs.io/f/abc", "notes.pdf", null, 0L,
            "General", "Semester 1"))
            .thenReturn(DocumentResponse.builder().id(6L).subject("General").build());

        mvc.perform(post("/api/documents/register/user/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileUrl\":\"https://utfs.io/f/abc\",\"fileName\":\"notes.pdf\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.subject").value("General"));
    }

    @Test
    void listReturnsDocuments() throws Exception {
        when(documentService.getAllDocuments(1L)).thenReturn(List.of(
            DocumentResponse.builder().fileName("notes.pdf").tags(List.of("exam")).build()));

        mvc.perform(get("/api/documents/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].fileName").value("notes.pdf"))
            .andExpect(jsonPath("$[0].tags[0]").value("exam"));
    }

    @Test
    void listCanBeNarrowedToASubject() throws Exception {
        when(documentService.getDocumentsBySubject(1L, "Physics"))
            .thenReturn(List.of(DocumentResponse.builder().subject("Physics").build()));

        mvc.perform(get("/api/documents/user/1/subject").param("subject", "Physics"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].subject").value("Physics"));
    }

    @Test
    void searchWithinASubject() throws Exception {
        when(documentService.searchDocuments(1L, "notes", "Physics"))
            .thenReturn(List.of(DocumentResponse.builder().id(6L).build()));

        mvc.perform(get("/api/documents/user/1/search").param("q", "notes").param("subject", "Physics"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(6));
    }

    @Test
    void searchAcrossAllSubjects() throws Exception {
        when(documentService.searchDocuments(1L, "notes", null))
            .thenReturn(List.of(DocumentResponse.builder().id(6L).build()));

        mvc.perform(get("/api/documents/user/1/search").param("q", "notes"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(6));
    }

    @Test
    void tagsAreReplaced() throws Exception {
        when(documentService.tagDocument(eq(1L), eq(6L),
            argThat(r -> r != null && List.of("exam", "week1").equals(r.getTags()))))
            .thenReturn(DocumentResponse.builder().id(6L).tags(List.of("exam", "week1")).build());

        mvc.perform(put("/api/documents/user/1/6/tags").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tags\":[\"exam\",\"week1\"]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tags", hasSize(2)));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/documents/user/1/6")).andExpect(status().isNoContent());

        verify(documentService).deleteDocument(1L, 6L);
    }

    @ParameterizedTest
    @CsvSource({
        "POST, /api/documents/register/user/2",
        "GET, /api/documents/user/2",
        "GET, /api/documents/user/2/subject?subject=Physics",
        "GET, /api/documents/user/2/search?q=notes",
        "PUT, /api/documents/user/2/6/tags",
        "DELETE, /api/documents/user/2/6"
    })
    void anotherStudentsDocumentsAreRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(documentService);
    }
}
