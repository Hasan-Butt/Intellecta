package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.ChecklistItemResponse;
import com.intellecta.intellecta_backend.service.ChecklistItemService;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChecklistItemControllerTest extends ControllerTestSupport {

    @Mock private ChecklistItemService checklistItemService;
    @InjectMocks private ChecklistItemController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
    }

    @Test
    void createAddsTheItemToTheExam() throws Exception {
        when(checklistItemService.createItem(eq(4L), argThat(r -> r != null && "Revise".equals(r.getDescription()))))
            .thenReturn(ChecklistItemResponse.builder().id(9L).description("Revise").examId(4L).build());

        mvc.perform(post("/api/checklist/exam/4").contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Revise\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(9))
            .andExpect(jsonPath("$.examId").value(4))
            .andExpect(jsonPath("$.done").value(false));
    }

    @Test
    void createRejectsABlankDescription() throws Exception {
        mvc.perform(post("/api/checklist/exam/4").contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\" \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.description").exists());

        verifyNoInteractions(checklistItemService);
    }

    @Test
    void listReturnsTheExamsItems() throws Exception {
        when(checklistItemService.getItemsByExam(4L))
            .thenReturn(List.of(ChecklistItemResponse.builder().id(9L).description("Revise").build()));

        mvc.perform(get("/api/checklist/exam/4"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].description").value("Revise"));
    }

    @Test
    void toggleReturnsTheNewState() throws Exception {
        when(checklistItemService.toggleDone(9L))
            .thenReturn(ChecklistItemResponse.builder().id(9L).done(true).build());

        mvc.perform(patch("/api/checklist/9/toggle"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.done").value(true));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/checklist/9")).andExpect(status().isNoContent());

        verify(checklistItemService).deleteItem(9L);
    }
}
