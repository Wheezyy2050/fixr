package io.reflectoring.demo.user;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

/**
 * Single answer to "is this caller an admin?".
 *
 * <p>ADMIN can come from the stored {@code users.role} or from
 * {@code ADMIN_EMAILS}, which is applied to the JWT {@code role} claim at login
 * without changing the database row. Controllers that have the JWT check the
 * claim directly; services without it read the security context, so both
 * sources behave the same everywhere.</p>
 */
public final class AdminAuthority {

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    private AdminAuthority() {
    }

    public static boolean isAdmin(User user) {
        if (user != null && user.getRole() == Role.ADMIN) {
            return true;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority()));
    }

    public static void requireAdmin(User user) {
        if (!isAdmin(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admins only");
        }
    }
}
