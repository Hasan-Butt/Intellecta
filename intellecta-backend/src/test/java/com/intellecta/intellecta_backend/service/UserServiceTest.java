package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.PasswordUpdateDto;
import com.intellecta.intellecta_backend.dto.request.ProfileUpdateDto;
import com.intellecta.intellecta_backend.dto.response.UserResponseDto;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Named.named;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @InjectMocks private UserService service;

    private User storedUser() {
        User user = student(1L);
        user.setBio("Old bio");
        user.setAvatarUrl("https://cdn.example.com/old.png");
        user.setStreakDays(4);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        return user;
    }

    private void saveReturnsItsArgument() {
        when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void profileExposesTheUsersDataAndPreferences() {
        storedUser().setAnonymousMode(true);

        UserResponseDto profile = service.getProfile(1L);

        assertThat(profile.getId()).isEqualTo(1L);
        assertThat(profile.getUsername()).isEqualTo("student1");
        assertThat(profile.getEmail()).isEqualTo("student1@example.com");
        assertThat(profile.getBio()).isEqualTo("Old bio");
        assertThat(profile.getAvatarUrl()).isEqualTo("https://cdn.example.com/old.png");
        assertThat(profile.getStreakDays()).isEqualTo(4);
        assertThat(profile.isStudyReminders()).isTrue();
        assertThat(profile.isAchievementAlerts()).isTrue();
        assertThat(profile.isWeeklyReports()).isFalse();
        assertThat(profile.isAnonymousMode()).isTrue();
        assertThat(profile.isHasPassword()).isTrue();
    }

    @Test
    void profileOfAGoogleAccountHasNoPassword() {
        storedUser().setPassword(null);

        assertThat(service.getProfile(1L).isHasPassword()).isFalse();
    }

    @Test
    void themeIsUnknownUntilTheUserPicksOne() {
        User user = storedUser();
        assertThat(service.getTheme(1L)).isNull();

        user.setTheme("playful");
        assertThat(service.getTheme(1L)).isEqualTo("playful");
    }

    @Test
    void updateChangesEveryProvidedField() {
        User user = storedUser();
        saveReturnsItsArgument();

        UserResponseDto profile = service.updateProfile(1L, new ProfileUpdateDto(
            "ada", "New bio", "https://cdn.example.com/new.png", false, false, true, true, "playful", "mini", null));

        verify(userRepository).save(user);
        assertThat(profile.getUsername()).isEqualTo("ada");
        assertThat(profile.getBio()).isEqualTo("New bio");
        assertThat(profile.getAvatarUrl()).isEqualTo("https://cdn.example.com/new.png");
        assertThat(profile.isStudyReminders()).isFalse();
        assertThat(profile.isAchievementAlerts()).isFalse();
        assertThat(profile.isWeeklyReports()).isTrue();
        assertThat(profile.isAnonymousMode()).isTrue();
        assertThat(profile.getTheme()).isEqualTo("playful");
    }

    @Test
    void updateKeepsFieldsThatAreNotProvided() {
        User user = storedUser();
        user.setWeeklyReports(true);
        user.setAnonymousMode(true);
        user.setTheme("dark");
        saveReturnsItsArgument();

        UserResponseDto profile =
            service.updateProfile(1L, new ProfileUpdateDto(null, null, null, null, null, null, null, null, null, null));

        assertThat(profile.getTheme()).isEqualTo("dark");
        assertThat(profile.getUsername()).isEqualTo("student1");
        assertThat(profile.getBio()).isEqualTo("Old bio");
        assertThat(profile.getAvatarUrl()).isEqualTo("https://cdn.example.com/old.png");
        assertThat(profile.isStudyReminders()).isTrue();
        assertThat(profile.isAchievementAlerts()).isTrue();
        assertThat(profile.isWeeklyReports()).isTrue();
        assertThat(profile.isAnonymousMode()).isTrue();
    }

    @Test
    void passwordChangeStoresTheEncodedNewPassword() {
        User user = storedUser();
        when(passwordEncoder.matches("current", "hashed")).thenReturn(true);
        when(passwordEncoder.encode("replacement")).thenReturn("new-hash");

        service.updatePassword(1L, new PasswordUpdateDto("current", "replacement"));

        assertThat(user.getPassword()).isEqualTo("new-hash");
        verify(userRepository).save(user);
    }

    @Test
    void passwordChangeRequiresTheCurrentPassword() {
        User user = storedUser();
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> service.updatePassword(1L, new PasswordUpdateDto("wrong", "replacement")))
            .hasMessage("Current password does not match");
        assertThat(user.getPassword()).isEqualTo("hashed");
        verify(userRepository, never()).save(any());
    }

    @Test
    void googleAccountsCannotChangeThePassword() {
        storedUser().setPassword(null);

        assertThatThrownBy(() -> service.updatePassword(1L, new PasswordUpdateDto("current", "replacement")))
            .hasMessage("Password changes are not supported for Google-linked accounts.");
        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
    }

    @Test
    void avatarUpdateStoresTheNewUrl() {
        User user = storedUser();
        saveReturnsItsArgument();

        UserResponseDto profile = service.updateAvatarUrl(1L, "https://cdn.example.com/new.png");

        assertThat(profile.getAvatarUrl()).isEqualTo("https://cdn.example.com/new.png");
        verify(userRepository).save(user);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void avatarUpdateRejectsABlankUrl(String avatarUrl) {
        User user = storedUser();

        assertThatThrownBy(() -> service.updateAvatarUrl(1L, avatarUrl)).hasMessage("avatarUrl is required");
        assertThat(user.getAvatarUrl()).isEqualTo("https://cdn.example.com/old.png");
        verify(userRepository, never()).save(any());
    }

    static Stream<Object> operations() {
        return Stream.of(
            named("get profile", (Consumer<UserService>) s -> s.getProfile(1L)),
            named("update profile", (Consumer<UserService>) s ->
                s.updateProfile(1L, new ProfileUpdateDto("ada", null, null, null, null, null, null, null, null, null))),
            named("update password", (Consumer<UserService>) s ->
                s.updatePassword(1L, new PasswordUpdateDto("current", "replacement"))),
            named("update avatar", (Consumer<UserService>) s ->
                s.updateAvatarUrl(1L, "https://cdn.example.com/new.png")));
    }

    @ParameterizedTest
    @MethodSource("operations")
    void everyOperationFailsForUnknownUser(Consumer<UserService> operation) {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());
        ThrowingCallable call = () -> operation.accept(service);

        assertThatThrownBy(call).hasMessage("User not found");
        verify(userRepository, never()).save(any());
    }

    @Test
    void theTimeZoneOfTheBrowserIsStored() {
        User user = storedUser();
        saveReturnsItsArgument();
        assertThat(service.getTimeZone(1L)).isNull();

        service.updateProfile(1L, new ProfileUpdateDto(null, null, null, null, null, null, null, null, null, "Asia/Karachi"));

        assertThat(user.getTimeZone()).isEqualTo("Asia/Karachi");
        assertThat(service.getTimeZone(1L)).isEqualTo("Asia/Karachi");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mars/Base", "", "<b>"})
    void anUnknownTimeZoneIsRefused(String timeZone) {
        User user = storedUser();
        ProfileUpdateDto update = new ProfileUpdateDto(null, null, null, null, null, null, null, null, null, timeZone);

        assertThatThrownBy(() -> service.updateProfile(1L, update)).isInstanceOf(IllegalArgumentException.class);
        assertThat(user.getTimeZone()).isNull();
        verify(userRepository, never()).save(any());
    }
}
