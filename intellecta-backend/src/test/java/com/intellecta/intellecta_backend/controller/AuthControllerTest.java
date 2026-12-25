package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.dto.response.LoginResponse;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.security.TokenBlacklistService;
import com.intellecta.intellecta_backend.service.AuthService;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import jakarta.servlet.http.Cookie;
import com.intellecta.intellecta_backend.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerTest extends ControllerTestSupport {

    private static final int SEVEN_DAYS = 7 * 24 * 60 * 60;

    @Mock private AuthService authService;
    @Mock private TokenBlacklistService tokenBlacklistService;
    @Mock private UserService userService;
    @InjectMocks private AuthController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = mvcFor(controller);
    }

    @Test
    void loginReturnsTheUserAndSetsAnHttpOnlySessionCookie() throws Exception {
        when(authService.login(argThat(r -> r != null
            && "ana@example.com".equals(r.getEmail()) && "secret".equals(r.getPassword()))))
            .thenReturn(new LoginResponse("jwt-1", 7L, "ana@example.com", UserRoles.STUDENT));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"password\":\"secret\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(7))
            .andExpect(jsonPath("$.role").value("STUDENT"))
            .andExpect(cookie().value("token", "jwt-1"))
            .andExpect(cookie().httpOnly("token", true))
            .andExpect(cookie().secure("token", false))
            .andExpect(cookie().sameSite("token", "Lax"))
            .andExpect(cookie().path("token", "/"))
            .andExpect(cookie().maxAge("token", SEVEN_DAYS));
    }

    @Test
    void cookiesAreMarkedSecureWhenConfigured() throws Exception {
        ReflectionTestUtils.setField(controller, "cookieSecure", true);
        when(authService.login(any()))
            .thenReturn(new LoginResponse("jwt-1", 7L, "ana@example.com", UserRoles.STUDENT));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"password\":\"secret\"}"))
            .andExpect(cookie().secure("token", true));
        mvc.perform(post("/api/auth/logout"))
            .andExpect(cookie().secure("token", true));
    }

    @Test
    void cookiesAreMarkedSecureOnEveryHttpsRequest() throws Exception {
        when(authService.login(any()))
            .thenReturn(new LoginResponse("jwt-1", 7L, "ana@example.com", UserRoles.STUDENT));

        mvc.perform(post("/api/auth/login").secure(true).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"password\":\"secret\"}"))
            .andExpect(cookie().secure("token", true));
        mvc.perform(post("/api/auth/logout").secure(true))
            .andExpect(cookie().secure("token", true));
    }

    @Test
    void loginRejectsInvalidCredentialsFormat() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.email").exists())
            .andExpect(jsonPath("$.fields.password").exists())
            .andExpect(cookie().doesNotExist("token"));

        verifyNoInteractions(authService);
    }

    @Test
    void failedLoginSetsNoCookie() throws Exception {
        when(authService.login(any())).thenThrow(new RuntimeException("Invalid email or password."));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"password\":\"wrong\"}"))
            .andExpect(jsonPath("$.message").value("Invalid email or password."))
            .andExpect(cookie().doesNotExist("token"));
    }

    @Test
    void googleLoginExchangesTheIdTokenForASessionCookie() throws Exception {
        when(authService.googleLogin(argThat(r -> r != null && "google-id-token".equals(r.getIdToken()))))
            .thenReturn(new LoginResponse("jwt-2", 8L, "bob@example.com", UserRoles.STUDENT));

        mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"google-id-token\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("bob@example.com"))
            .andExpect(cookie().value("token", "jwt-2"))
            .andExpect(cookie().httpOnly("token", true));
    }

    @Test
    void googleLoginRejectsABlankIdToken() throws Exception {
        mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON).content("{\"idToken\":\" \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.idToken").exists());

        verifyNoInteractions(authService);
    }

    @Test
    void registerLogsTheNewUserIn() throws Exception {
        when(authService.register(argThat(r -> r != null && "carl".equals(r.getUsername())
            && "carl@example.com".equals(r.getEmail()) && "secret".equals(r.getPassword())
            && "secret".equals(r.getConfirmPassword()))))
            .thenReturn(new LoginResponse("jwt-3", 9L, "carl@example.com", UserRoles.STUDENT));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"carl","email":"carl@example.com","password":"secret","confirmPassword":"secret"}"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(9))
            .andExpect(cookie().value("token", "jwt-3"))
            .andExpect(cookie().httpOnly("token", true));
    }

    @Test
    void registerRejectsInvalidFieldsAndNamesThem() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"username":"ab","email":"nope","password":"secret"}"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fields.username").exists())
            .andExpect(jsonPath("$.fields.email").exists())
            .andExpect(jsonPath("$.fields.confirmPassword").exists())
            .andExpect(jsonPath("$.fields.password").doesNotExist());

        verifyNoInteractions(authService);
    }

    @Test
    void logoutRevokesTheCookieTokenAndClearsTheCookie() throws Exception {
        mvc.perform(post("/api/auth/logout")
                .cookie(new Cookie("theme", "dark"), new Cookie("token", "cookie-jwt"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer header-jwt"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Logged out successfully"))
            .andExpect(cookie().value("token", ""))
            .andExpect(cookie().maxAge("token", 0))
            .andExpect(cookie().path("token", "/"))
            .andExpect(cookie().httpOnly("token", true));

        verify(tokenBlacklistService).blacklist("cookie-jwt");
        verify(tokenBlacklistService, never()).blacklist("header-jwt");
    }

    @Test
    void logoutFallsBackToTheBearerToken() throws Exception {
        mvc.perform(post("/api/auth/logout").cookie(new Cookie("theme", "dark"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer header-jwt"))
            .andExpect(status().isOk());

        verify(tokenBlacklistService).blacklist("header-jwt");
    }

    @Test
    void logoutIgnoresNonBearerAuthorization() throws Exception {
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Basic abc"))
            .andExpect(status().isOk())
            .andExpect(cookie().maxAge("token", 0));

        verify(tokenBlacklistService).blacklist(null);
    }

    @Test
    void meReturnsTheAuthenticatedIdentity() throws Exception {
        AuthTestSupport.loginAsAdmin(3L);

        mvc.perform(get("/api/auth/me"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(3))
            .andExpect(jsonPath("$.email").value("user3@example.com"))
            .andExpect(jsonPath("$.role").value("ADMIN"))
            .andExpect(jsonPath("$.theme").doesNotExist())
            // Present but empty, which tells the browser that this server wants to know it.
            .andExpect(content().string(containsString("\"timeZone\":null")));
    }

    @Test
    void meIncludesTheSavedThemeAndTimeZone() throws Exception {
        AuthTestSupport.loginAsStudent(1L);
        when(userService.getTheme(1L)).thenReturn("playful");
        when(userService.getTimeZone(1L)).thenReturn("Asia/Karachi");

        mvc.perform(get("/api/auth/me"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.theme").value("playful"))
            .andExpect(jsonPath("$.timeZone").value("Asia/Karachi"));
    }

    @Test
    void meRefusesAnonymousCallers() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }
}
