package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.TopicResponse;
import com.intellecta.intellecta_backend.enums.TopicStatus;
import com.intellecta.intellecta_backend.service.TopicService;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasKey;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TopicControllerTest extends ControllerTestSupport {

    @Mock private TopicService topicService;
    @InjectMocks private TopicController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
    }

    @Test
    void createReturnsTheSavedTopic() throws Exception {
        when(topicService.createTopic(eq(5L), argThat(r -> r != null && "Kinematics".equals(r.getTitle())
            && r.getStatus() == TopicStatus.IN_PROGRESS && Long.valueOf(4L).equals(r.getExamId()))))
            .thenReturn(TopicResponse.builder().id(8L).title("Kinematics").status("IN_PROGRESS").examId(4L).build());

        mvc.perform(post("/api/topics/subject/5").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Kinematics\",\"status\":\"IN_PROGRESS\",\"examId\":4}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(8))
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andExpect(jsonPath("$.examId").value(4));
    }

    @Test
    void createRejectsAMissingTitle() throws Exception {
        mvc.perform(post("/api/topics/subject/5").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.title").exists());

        verifyNoInteractions(topicService);
    }

    @Test
    void listReturnsTheSubjectsTopics() throws Exception {
        when(topicService.getTopicsBySubject(5L))
            .thenReturn(List.of(TopicResponse.builder().title("Kinematics").subjectId(5L).build()));

        mvc.perform(get("/api/topics/subject/5"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Kinematics"))
            .andExpect(jsonPath("$[0].subjectId").value(5));
    }

    @Test
    void listReturnsTheExamsTopics() throws Exception {
        when(topicService.getTopicsByExam(4L))
            .thenReturn(List.of(TopicResponse.builder().title("Optics").examId(4L).build()));

        mvc.perform(get("/api/topics/exam/4"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Optics"));
    }

    @Test
    void bulkStatusPassesEveryUpdate() throws Exception {
        mvc.perform(put("/api/topics/bulk-status").contentType(MediaType.APPLICATION_JSON).content("""
                {"updates":[{"id":8,"status":"MASTERED"},{"id":9,"status":"REVIEWED"}]}"""))
            .andExpect(status().isOk());

        verify(topicService).bulkUpdateStatuses(argThat(r -> r.getUpdates().size() == 2
            && r.getUpdates().get(0).getId() == 8L && "MASTERED".equals(r.getUpdates().get(0).getStatus())
            && r.getUpdates().get(1).getId() == 9L && "REVIEWED".equals(r.getUpdates().get(1).getStatus())));
    }

    @Test
    void bulkStatusRejectsANullUpdate() throws Exception {
        mvc.perform(put("/api/topics/bulk-status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"updates\":[null]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields", hasKey("updates[0]")));

        verifyNoInteractions(topicService);
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/topics/8")).andExpect(status().isNoContent());

        verify(topicService).deleteTopic(8L);
    }
}
