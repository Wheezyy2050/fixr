package io.reflectoring.demo.auth;

import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/* ADMIN_EMAILS overrides the role in the token, never the stored row. */
class TokenServiceTest {

    /* effectiveRole never touches the encoder, so this stub is enough. */
    private final TokenService tokens = new TokenService(claims -> null, 60, " Admin@Fixr.co.za ,, ");

    @Test
    void adminEmailsOverrideTheStoredRoleCaseInsensitively() {
        User user = new User();
        user.setEmail("admin@fixr.co.za");
        user.setRole(Role.CUSTOMER);

        assertEquals(Role.ADMIN, tokens.effectiveRole(user));
    }

    @Test
    void otherAccountsKeepTheirStoredRole() {
        User user = new User();
        user.setEmail("someone@example.com");
        user.setRole(Role.PROVIDER);

        assertEquals(Role.PROVIDER, tokens.effectiveRole(user));
    }
}
