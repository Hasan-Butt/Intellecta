package com.intellecta.intellecta_backend.filter;

import com.intellecta.intellecta_backend.security.TokenBlacklistService;
import com.intellecta.intellecta_backend.security.UserPrincipal;
import com.intellecta.intellecta_backend.util.JwtUtil;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsAdmin;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.logout;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    private static final String EMAIL = "student1@example.com";

    @Mock private JwtUtil jwtUtil;
    @Mock private TokenBlacklistService tokenBlacklistService;
    @InjectMocks private JwtAuthFilter filter;

    private final MockHttpServletRequest request = new MockHttpServletRequest();

    @AfterEach
    void clearLogin() {
        logout();
    }

    private Authentication authenticationAfterFilter() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.getRequest()).as("the request always continues down the chain").isNotNull();
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private void tokenBelongsToStudent(String token) {
        when(jwtUtil.extractUsername(token)).thenReturn(EMAIL);
        when(jwtUtil.extractRole(token)).thenReturn("STUDENT");
        when(jwtUtil.extractUserId(token)).thenReturn(1L);
    }

    @Test
    void aValidCookieLogsTheUserIn() throws Exception {
        request.setCookies(new Cookie("theme", "dark"), new Cookie("token", "jwt"));
        tokenBelongsToStudent("jwt");
        when(jwtUtil.validateToken("jwt", EMAIL)).thenReturn(true);

        Authentication authentication = authenticationAfterFilter();

        assertThat(authentication.getPrincipal()).isInstanceOfSatisfying(UserPrincipal.class, principal -> {
            assertThat(principal.getId()).isEqualTo(1L);
            assertThat(principal.getUsername()).isEqualTo(EMAIL);
        });
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
            .containsExactly("ROLE_STUDENT");
    }

    @Test
    void aBearerHeaderWorksWithoutACookie() throws Exception {
        request.addHeader("Authorization", "Bearer jwt");
        tokenBelongsToStudent("jwt");
        when(jwtUtil.validateToken("jwt", EMAIL)).thenReturn(true);

        assertThat(authenticationAfterFilter().getName()).isEqualTo(EMAIL);
    }

    @Test
    void theCookieWinsOverTheHeader() throws Exception {
        request.setCookies(new Cookie("token", "from-cookie"));
        request.addHeader("Authorization", "Bearer from-header");
        tokenBelongsToStudent("from-cookie");
        when(jwtUtil.validateToken("from-cookie", EMAIL)).thenReturn(true);

        assertThat(authenticationAfterFilter().getName()).isEqualTo(EMAIL);
    }

    @Test
    void requestsWithoutATokenStayAnonymous() throws Exception {
        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");

        assertThat(authenticationAfterFilter()).isNull();
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void aBlankCookieStaysAnonymous() throws Exception {
        request.setCookies(new Cookie("token", ""));

        assertThat(authenticationAfterFilter()).isNull();
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void anUnreadableTokenStaysAnonymous() throws Exception {
        request.setCookies(new Cookie("token", "garbage"));
        when(jwtUtil.extractUsername("garbage")).thenThrow(new IllegalArgumentException("not a token"));

        assertThat(authenticationAfterFilter()).isNull();
    }

    @Test
    void aLoggedOutTokenStaysAnonymous() throws Exception {
        request.setCookies(new Cookie("token", "jwt"));
        tokenBelongsToStudent("jwt");
        when(jwtUtil.validateToken("jwt", EMAIL)).thenReturn(true);
        when(tokenBlacklistService.isBlacklisted("jwt")).thenReturn(true);

        assertThat(authenticationAfterFilter()).isNull();
    }

    @Test
    void aTokenThatFailsValidationStaysAnonymous() throws Exception {
        request.setCookies(new Cookie("token", "jwt"));
        tokenBelongsToStudent("jwt");
        when(jwtUtil.validateToken("jwt", EMAIL)).thenReturn(false);

        assertThat(authenticationAfterFilter()).isNull();
    }

    @Test
    void anExistingLoginIsNotReplaced() throws Exception {
        loginAsAdmin(99L);
        request.setCookies(new Cookie("token", "jwt"));
        tokenBelongsToStudent("jwt");

        assertThat(authenticationAfterFilter().getPrincipal())
            .isInstanceOfSatisfying(UserPrincipal.class, p -> assertThat(p.getId()).isEqualTo(99L));
    }
}
