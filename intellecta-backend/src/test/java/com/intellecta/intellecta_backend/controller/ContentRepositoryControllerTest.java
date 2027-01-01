package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.AdaptiveCategoryDto;
import com.intellecta.intellecta_backend.model.SubjectCategory;
import com.intellecta.intellecta_backend.model.SubjectTopic;
import com.intellecta.intellecta_backend.service.ContentRepositoryService;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ContentRepositoryControllerTest extends ControllerTestSupport {

    @Mock private ContentRepositoryService contentRepositoryService;
    @InjectMocks private ContentRepositoryController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
    }

    @Test
    void categoriesIncludeTheirQuizCount() throws Exception {
        when(contentRepositoryService.getAllCategories())
            .thenReturn(List.of(SubjectCategory.builder().id(2L).name("Algorithms").quizCount(6L).build()));

        mvc.perform(get("/api/content/categories"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Algorithms"))
            .andExpect(jsonPath("$[0].quizCount").value(6));
    }

    @Test
    void adaptiveStatsAreReturned() throws Exception {
        when(contentRepositoryService.getAdaptiveStats()).thenReturn(List.of(
            AdaptiveCategoryDto.builder().categoryName("Algorithms").failureRate(62.5).totalAttempts(8).build()));

        mvc.perform(get("/api/content/adaptive-stats"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].categoryName").value("Algorithms"))
            .andExpect(jsonPath("$[0].failureRate").value(62.5))
            .andExpect(jsonPath("$[0].totalAttempts").value(8));
    }

    @Test
    void createCategoryReturnsTheSavedCategory() throws Exception {
        when(contentRepositoryService.createCategory(
            SubjectCategory.builder().name("Algorithms").iconName("Brain").build()))
            .thenReturn(SubjectCategory.builder().id(2L).name("Algorithms").build());

        mvc.perform(post("/api/content/categories").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Algorithms\",\"iconName\":\"Brain\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(2));
    }

    @Test
    void updateCategoryTargetsTheCategoryInThePath() throws Exception {
        when(contentRepositoryService.updateCategory(2L, SubjectCategory.builder().name("Graphs").build()))
            .thenReturn(SubjectCategory.builder().id(2L).name("Graphs").build());

        mvc.perform(put("/api/content/categories/2").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Graphs\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Graphs"));
    }

    @Test
    void topicsAreListedWithoutTheirParentCategory() throws Exception {
        SubjectCategory category = SubjectCategory.builder().id(2L).name("Algorithms").build();
        when(contentRepositoryService.getTopicsByCategory(2L))
            .thenReturn(List.of(SubjectTopic.builder().id(5L).name("Sorting").category(category).build()));

        mvc.perform(get("/api/content/categories/2/topics"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Sorting"))
            .andExpect(jsonPath("$[0].category").doesNotExist());
    }

    @Test
    void addTopicUsesTheNameFromTheBody() throws Exception {
        when(contentRepositoryService.addTopicToCategory(2L, "Sorting"))
            .thenReturn(SubjectTopic.builder().id(5L).name("Sorting").build());

        mvc.perform(post("/api/content/categories/2/topics").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Sorting\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(5));
    }

    @Test
    void deleteCategoryReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/content/categories/2")).andExpect(status().isNoContent());

        verify(contentRepositoryService).deleteCategory(2L);
    }

    @Test
    void deleteTopicReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/content/topics/5")).andExpect(status().isNoContent());

        verify(contentRepositoryService).deleteTopic(5L);
    }
}
