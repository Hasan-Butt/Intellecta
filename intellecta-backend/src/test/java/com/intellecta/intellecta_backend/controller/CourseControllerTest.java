package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.CourseResponse;
import com.intellecta.intellecta_backend.enums.CourseDifficulty;
import com.intellecta.intellecta_backend.service.CourseService;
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

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CourseControllerTest extends ControllerTestSupport {

    private static final String VALID_COURSE = """
        {"courseName":"Databases","examDate":"2027-01-20","difficulty":"HARD","plannedHoursPerDay":2.5}""";

    @Mock private CourseService courseService;
    @InjectMocks private CourseController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void listReturnsCourses() throws Exception {
        when(courseService.getCourses(1L)).thenReturn(List.of(
            CourseResponse.builder().id(3L).courseName("Databases").daysUntilExam(12).build()));

        mvc.perform(get("/api/courses/user/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].courseName").value("Databases"))
            .andExpect(jsonPath("$[0].daysUntilExam").value(12));
    }

    @Test
    void addReturnsTheSavedCourse() throws Exception {
        when(courseService.addCourse(eq(1L), argThat(r -> r != null && "Databases".equals(r.getCourseName())
            && LocalDate.of(2027, 1, 20).equals(r.getExamDate())
            && r.getDifficulty() == CourseDifficulty.HARD && r.getPlannedHoursPerDay() == 2.5)))
            .thenReturn(CourseResponse.builder().id(3L).courseName("Databases")
                .difficulty(CourseDifficulty.HARD).build());

        mvc.perform(post("/api/courses/user/1").contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(3))
            .andExpect(jsonPath("$.difficulty").value("HARD"));
    }

    @Test
    void addRejectsInvalidFieldsAndNamesThem() throws Exception {
        mvc.perform(post("/api/courses/user/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"plannedHoursPerDay\":25}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.courseName").exists())
            .andExpect(jsonPath("$.fields.examDate").exists())
            .andExpect(jsonPath("$.fields.difficulty").exists())
            .andExpect(jsonPath("$.fields.plannedHoursPerDay").exists());

        verifyNoInteractions(courseService);
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mvc.perform(delete("/api/courses/user/1/3")).andExpect(status().isNoContent());

        verify(courseService).deleteCourse(1L, 3L);
    }

    @ParameterizedTest
    @CsvSource({"GET, /api/courses/user/2", "POST, /api/courses/user/2", "DELETE, /api/courses/user/2/3"})
    void anotherStudentsCoursesAreRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content(VALID_COURSE))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(courseService);
    }
}
