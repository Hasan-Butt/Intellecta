package com.intellecta.intellecta_backend.support;

import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.security.UserPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

/** Helpers for tests that exercise code guarded by {@code SecurityUtils}. */
public final class AuthTestSupport {

    private AuthTestSupport() {}

    public static void loginAsStudent(long userId) {
        login(userId, "STUDENT");
    }

    public static void loginAsAdmin(long userId) {
        login(userId, "ADMIN");
    }

    public static void logout() {
        SecurityContextHolder.clearContext();
    }

    /** User has no id setter because the database assigns it, so tests set it reflectively. */
    public static User student(long id) {
        User user = new User("student" + id, "student" + id + "@example.com", "hashed", UserRoles.STUDENT);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static void login(long userId, String role) {
        UserPrincipal principal = new UserPrincipal(userId, "user" + userId + "@example.com", role);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
