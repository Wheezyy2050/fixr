package io.reflectoring.demo.notification;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/* HTTP contract for notification clearing, exercised through MockMvc. */
class NotificationControllerHttpTest {

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final User customerA = mock(User.class);
    private final User customerB = mock(User.class);
    private final Jwt jwtA = mock(Jwt.class);
    private final Job job = new Job();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        NotificationController controller = new NotificationController(
                notifications, new NotificationService(notifications), users);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        when(customerA.getId()).thenReturn(1L);
        when(customerB.getId()).thenReturn(2L);
        when(jwtA.getSubject()).thenReturn("a@example.com");
        when(users.findByEmail("a@example.com")).thenReturn(Optional.of(customerA));
        job.setTrade(Trade.PLUMBER);
        job.setTitle("Geyser dripping from valve");
        job.setArea("Midrand");
        job.setStatus(JobStatus.BOOKED);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void signInAsA() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwtA, null, List.of()));
    }

    private Notification notification(User owner, String title) {
        Notification notification = new Notification();
        notification.setUser(owner);
        notification.setJob(job);
        notification.setTradeCategory(Trade.PLUMBER);
        notification.setTitle(title);
        notification.setMessage(title);
        return notification;
    }

    @Test
    void deleteOwnNotificationReturns204() throws Exception {
        Notification own = notification(customerA, "A one");
        when(notifications.findById(any())).thenReturn(Optional.of(own));
        signInAsA();

        mvc.perform(delete("/api/notifications/7"))
                .andExpect(status().isNoContent());

        verify(notifications).delete(own);
    }

    @Test
    void deleteAnotherUsersNotificationReturns404AndDeletesNothing() throws Exception {
        when(notifications.findById(any()))
                .thenReturn(Optional.of(notification(customerB, "B one")));
        signInAsA();

        mvc.perform(delete("/api/notifications/99"))
                .andExpect(status().isNotFound());

        verify(notifications, never()).delete(any());
    }

    @Test
    void deleteAllReturnsDeletedCountJson() throws Exception {
        when(notifications.deleteByUser(customerA)).thenReturn(2L);
        signInAsA();

        mvc.perform(delete("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.deleted").value(2));

        verify(notifications).deleteByUser(customerA);
        verify(notifications, never()).deleteByUser(customerB);
    }
}
