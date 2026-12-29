package io.reflectoring.demo.auth;

import io.reflectoring.demo.user.AccountDeletionService;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP contract for authenticated DELETE /api/me. */
class MeControllerDeleteHttpTest {

    private final UserRepository users = mock(UserRepository.class);
    private final AccountDeletionService deletion = mock(AccountDeletionService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new MeController(users, deletion))
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .build();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(String email) {
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(email);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwt, null, List.of()));
    }

    @Test
    void deleteMeReturns204AndErasesSignedInUser() throws Exception {
        User user = new User();
        user.setEmail("me@example.com");
        user.setRole(Role.CUSTOMER);
        signIn("me@example.com");
        when(users.findByEmail("me@example.com")).thenReturn(Optional.of(user));

        mvc.perform(delete("/api/me")).andExpect(status().isNoContent());

        verify(deletion).delete(user);
    }

    @Test
    void deleteMeWithoutMatchingUserReturns401AndDeletesNothing() throws Exception {
        signIn("ghost@example.com");
        when(users.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        mvc.perform(delete("/api/me")).andExpect(status().isUnauthorized());

        verifyNoInteractions(deletion);
    }
}
