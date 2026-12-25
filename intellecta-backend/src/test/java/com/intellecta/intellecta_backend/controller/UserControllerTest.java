package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.request.PasswordUpdateDto;
import com.intellecta.intellecta_backend.dto.request.ProfileUpdateDto;
import com.intellecta.intellecta_backend.dto.response.UserResponseDto;
import com.intellecta.intellecta_backend.service.UserService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserControllerTest extends ControllerTestSupport {

    @Mock private UserService userService;
    @InjectMocks private UserController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
        AuthTestSupport.loginAsStudent(1L);
    }

    @Test
    void profileIsReturned() throws Exception {
        when(userService.getProfile(1L))
            .thenReturn(UserResponseDto.builder().id(1L).username("ana").hasPassword(true).build());

        mvc.perform(get("/api/users/1/profile"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("ana"))
            .andExpect(jsonPath("$.hasPassword").value(true));
    }

    @Test
    void profileUpdateLeavesOmittedFieldsUnset() throws Exception {
        when(userService.updateProfile(1L, new ProfileUpdateDto(null, "Hi", null, false, null, null, null, null, null, null)))
            .thenReturn(UserResponseDto.builder().id(1L).bio("Hi").studyReminders(false).build());

        mvc.perform(put("/api/users/1/profile").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bio\":\"Hi\",\"studyReminders\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.bio").value("Hi"))
            .andExpect(jsonPath("$.studyReminders").value(false));
    }

    @Test
    void aThemeIsSavedToTheAccount() throws Exception {
        when(userService.updateProfile(1L, new ProfileUpdateDto(null, null, null, null, null, null, null, "playful", null, null)))
            .thenReturn(UserResponseDto.builder().id(1L).theme("playful").build());

        mvc.perform(put("/api/users/1/profile").contentType(MediaType.APPLICATION_JSON)
                .content("{\"theme\":\"playful\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.theme").value("playful"));
    }

    @Test
    void anUnknownThemeIsRejected() throws Exception {
        mvc.perform(put("/api/users/1/profile").contentType(MediaType.APPLICATION_JSON)
                .content("{\"theme\":\"neon\"}"))
            .andExpect(status().isBadRequest());

        verify(userService, never()).updateProfile(any(), any());
    }

    @Test
    void passwordChangeConfirms() throws Exception {
        mvc.perform(put("/api/users/1/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"old-pass\",\"newPassword\":\"new-pass\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Password updated successfully"));

        verify(userService).updatePassword(1L, new PasswordUpdateDto("old-pass", "new-pass"));
    }

    @Test
    void passwordChangeExplainsAWrongCurrentPassword() throws Exception {
        doThrow(new RuntimeException("Current password does not match"))
            .when(userService).updatePassword(eq(1L), any());

        mvc.perform(put("/api/users/1/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"wrong\",\"newPassword\":\"new-pass\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Current password does not match"));
    }

    @Test
    void avatarUrlIsReadFromTheBody() throws Exception {
        when(userService.updateAvatarUrl(1L, "https://utfs.io/f/me.png"))
            .thenReturn(UserResponseDto.builder().avatarUrl("https://utfs.io/f/me.png").build());

        mvc.perform(post("/api/users/1/avatar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatarUrl\":\"https://utfs.io/f/me.png\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.avatarUrl").value("https://utfs.io/f/me.png"));
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/users/2/profile", "PUT, /api/users/2/profile",
        "PUT, /api/users/2/password", "POST, /api/users/2/avatar"
    })
    void anotherUsersAccountIsRefused(HttpMethod method, String path) throws Exception {
        mvc.perform(request(method, path).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }

    @Test
    void adminsCanOpenAnyProfile() throws Exception {
        AuthTestSupport.loginAsAdmin(9L);
        when(userService.getProfile(1L)).thenReturn(UserResponseDto.builder().id(1L).build());

        mvc.perform(get("/api/users/1/profile"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1));
    }
}
