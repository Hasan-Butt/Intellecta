package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.GoogleLoginRequest;
import com.intellecta.intellecta_backend.dto.request.LoginRequest;
import com.intellecta.intellecta_backend.dto.request.RegisterRequest;
import com.intellecta.intellecta_backend.dto.response.LoginResponse;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.event.UserLoginEvent;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final String EMAIL = "student1@example.com";
    private static final String GOOGLE_USERINFO = "https://www.googleapis.com/oauth2/v3/userinfo";

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;
    @Mock private ApplicationEventPublisher eventPublisher;
    @InjectMocks private AuthServiceImpl service;

    private RegisterRequest registration(String password, String confirmation) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("ada");
        request.setEmail("ada@example.com");
        request.setPassword(password);
        request.setConfirmPassword(confirmation);
        return request;
    }

    private void saveAssignsId(long id) {
        when(userRepository.save(any(User.class))).thenAnswer(call -> {
            User user = call.getArgument(0);
            ReflectionTestUtils.setField(user, "id", id);
            return user;
        });
    }

    private MockedConstruction<RestTemplate> googleReturns(Map<String, Object> userInfo) {
        return mockConstruction(RestTemplate.class, (rest, context) ->
            when(rest.exchange(eq(GOOGLE_USERINFO), eq(HttpMethod.GET), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(userInfo)));
    }

    private Map<String, Object> userInfo(String email, String name) {
        Map<String, Object> info = new HashMap<>();
        info.put("email", email);
        info.put("name", name);
        return info;
    }

    @Test
    void loginReturnsATokenAndAnnouncesTheLogin() {
        User user = student(1L);
        when(userRepository.findByEmail(EMAIL)).thenReturn(user);
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(jwtUtil.generateToken(EMAIL, 1L, "STUDENT")).thenReturn("jwt");

        LoginResponse response = service.login(new LoginRequest(EMAIL, "password"));

        assertThat(response).isEqualTo(new LoginResponse("jwt", 1L, EMAIL, UserRoles.STUDENT));
        ArgumentCaptor<UserLoginEvent> event = ArgumentCaptor.forClass(UserLoginEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().getUser()).isSameAs(user);
        assertThat(event.getValue().getLoginTime()).isNotNull();
    }

    @Test
    void loginRejectsAWrongPassword() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(student(1L));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "wrong")))
            .hasMessage("Invalid email or password.");
        verifyNoInteractions(jwtUtil, eventPublisher);
    }

    @Test
    void loginGivesTheSameErrorForAnUnknownEmail() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(null);

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "password")))
            .hasMessage("Invalid email or password.");
        verifyNoInteractions(jwtUtil, eventPublisher);
    }

    @Test
    void loginRejectsAPasswordForAGoogleOnlyAccount() {
        User googleUser = student(1L);
        googleUser.setPassword(null);
        when(userRepository.findByEmail(EMAIL)).thenReturn(googleUser);

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "password")))
            .hasMessage("Invalid email or password.");
        verifyNoInteractions(passwordEncoder, jwtUtil);
    }

    @Test
    void loginRejectsAnOverlongPasswordBeforeHashingIt() {
        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "x".repeat(129))))
            .hasMessage("Invalid email or password.");
        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void registerCreatesAStudentWithAHashedPassword() {
        when(userRepository.findByEmail("ada@example.com")).thenReturn(null);
        when(passwordEncoder.encode("password")).thenReturn("hashed");
        when(jwtUtil.generateToken("ada@example.com", 8L, "STUDENT")).thenReturn("jwt");
        saveAssignsId(8L);

        LoginResponse response = service.register(registration("password", "password"));

        assertThat(response).isEqualTo(new LoginResponse("jwt", 8L, "ada@example.com", UserRoles.STUDENT));
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("ada");
        assertThat(saved.getValue().getPassword()).isEqualTo("hashed");
    }

    @Test
    void registerRejectsMismatchedPasswords() {
        assertThatThrownBy(() -> service.register(registration("password", "passw0rd")))
            .hasMessage("Passwords do not match.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsATakenEmail() {
        when(userRepository.findByEmail("ada@example.com")).thenReturn(student(1L));

        assertThatThrownBy(() -> service.register(registration("password", "password")))
            .hasMessage("An account with this email already exists.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsAnOverlongPassword() {
        String tooLong = "x".repeat(129);

        assertThatThrownBy(() -> service.register(registration(tooLong, tooLong)))
            .hasMessage("Password exceeds maximum length.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void googleLoginSignsInAnExistingUserWithTheirOwnRole() {
        User admin = student(1L);
        admin.setRole(UserRoles.ADMIN);
        when(userRepository.findByEmail(EMAIL)).thenReturn(admin);
        when(jwtUtil.generateToken(EMAIL, 1L, "ADMIN")).thenReturn("jwt");

        try (var google = googleReturns(userInfo(EMAIL, "Someone"))) {
            LoginResponse response = service.googleLogin(new GoogleLoginRequest("google-token"));

            assertThat(response).isEqualTo(new LoginResponse("jwt", 1L, EMAIL, UserRoles.ADMIN));
            ArgumentCaptor<HttpEntity<?>> sent = ArgumentCaptor.captor();
            verify(google.constructed().getFirst())
                .exchange(eq(GOOGLE_USERINFO), eq(HttpMethod.GET), sent.capture(), eq(Map.class));
            assertThat(sent.getValue().getHeaders().getFirst("Authorization")).isEqualTo("Bearer google-token");
        }
        verify(userRepository, never()).save(any());
    }

    @Test
    void googleLoginCreatesAStudentOnFirstUse() {
        when(jwtUtil.generateToken("ada@example.com", 8L, "STUDENT")).thenReturn("jwt");
        saveAssignsId(8L);

        try (var google = googleReturns(userInfo("ada@example.com", "Ada Lovelace"))) {
            assertThat(service.googleLogin(new GoogleLoginRequest("google-token")).getUserId()).isEqualTo(8L);
        }

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("Ada Lovelace");
        assertThat(saved.getValue().getRole()).isEqualTo(UserRoles.STUDENT);
        assertThat(saved.getValue().getPassword()).isNull();
    }

    @Test
    void googleLoginFallsBackToTheEmailForTheUsername() {
        saveAssignsId(8L);

        try (var google = googleReturns(userInfo("ada@example.com", null))) {
            service.googleLogin(new GoogleLoginRequest("google-token"));
        }

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("ada");
    }

    @Test
    void googleLoginFailsWithoutAnEmail() {
        try (var google = googleReturns(userInfo(null, "Ada"))) {
            assertThatThrownBy(() -> service.googleLogin(new GoogleLoginRequest("google-token")))
                .hasMessage("Google authentication failed: Could not retrieve email from Google.");
        }
        verifyNoInteractions(userRepository, jwtUtil);
    }

    @Test
    void googleLoginFailsOnAnEmptyResponse() {
        try (var google = googleReturns(null)) {
            assertThatThrownBy(() -> service.googleLogin(new GoogleLoginRequest("google-token")))
                .hasMessage("Google authentication failed: Empty response from Google.");
        }
        verifyNoInteractions(userRepository, jwtUtil);
    }

    @Test
    void googleLoginFailsWhenGoogleRejectsTheToken() {
        try (var google = mockConstruction(RestTemplate.class, (rest, context) ->
            when(rest.exchange(eq(GOOGLE_USERINFO), eq(HttpMethod.GET), any(HttpEntity.class), eq(Map.class)))
                .thenThrow(new ResourceAccessException("401 Unauthorized")))) {
            assertThatThrownBy(() -> service.googleLogin(new GoogleLoginRequest("bad")))
                .hasMessageStartingWith("Google authentication failed: ")
                .hasCauseInstanceOf(ResourceAccessException.class);
        }
        verifyNoInteractions(userRepository, jwtUtil);
    }
}
