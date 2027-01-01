package com.intellecta.intellecta_backend.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsAdmin;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsStudent;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.logout;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityUtilsTest {

    @AfterEach
    void clearLogin() {
        logout();
    }

    @Test
    void authenticatedUserIsTheLoggedInPrincipal() {
        loginAsStudent(1L);

        UserPrincipal principal = SecurityUtils.getAuthenticatedUser();

        assertThat(principal.getId()).isEqualTo(1L);
        assertThat(principal.getRole()).isEqualTo("STUDENT");
    }

    @Test
    void nobodyIsAuthenticatedWithoutALogin() {
        assertThatThrownBy(SecurityUtils::getAuthenticatedUser)
            .isInstanceOf(AccessDeniedException.class).hasMessageContaining("not authenticated");
    }

    @Test
    void anUnverifiedAuthenticationIsRefused() {
        UserPrincipal principal = new UserPrincipal(1L, "user1@example.com", "ADMIN");
        SecurityContextHolder.getContext()
            .setAuthentication(UsernamePasswordAuthenticationToken.unauthenticated(principal, null));

        assertThatThrownBy(SecurityUtils::getAuthenticatedUser)
            .isInstanceOf(AccessDeniedException.class).hasMessageContaining("not authenticated");
    }

    @Test
    void anUnexpectedPrincipalTypeIsRefused() {
        SecurityContextHolder.getContext()
            .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("anonymousUser", null, List.of()));

        assertThatThrownBy(SecurityUtils::getAuthenticatedUser)
            .isInstanceOf(AccessDeniedException.class).hasMessageContaining("Invalid security principal");
    }

    @Test
    void studentsMayOnlyAccessTheirOwnResources() {
        loginAsStudent(1L);

        assertThatCode(() -> SecurityUtils.validateUser(1L)).doesNotThrowAnyException();
        assertThatThrownBy(() -> SecurityUtils.validateUser(2L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void adminsMayAccessAnyonesResources() {
        loginAsAdmin(99L);

        assertThatCode(() -> SecurityUtils.validateUser(1L)).doesNotThrowAnyException();
    }

    @Test
    void validateUserNeedsAnId() {
        loginAsAdmin(99L);

        assertThatThrownBy(() -> SecurityUtils.validateUser(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validateAdminLetsOnlyAdminsThrough() {
        loginAsAdmin(99L);
        assertThatCode(SecurityUtils::validateAdmin).doesNotThrowAnyException();

        loginAsStudent(1L);
        assertThatThrownBy(SecurityUtils::validateAdmin)
            .isInstanceOf(AccessDeniedException.class).hasMessageContaining("Administrator role required");
    }
}
