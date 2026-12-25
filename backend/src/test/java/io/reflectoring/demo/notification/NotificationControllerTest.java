package io.reflectoring.demo.notification;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationControllerTest {

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final User customerA = mock(User.class);
    private final User customerB = mock(User.class);
    private final User provider = mock(User.class);
    private final Jwt jwtA = mock(Jwt.class);
    private final Jwt jwtB = mock(Jwt.class);
    private final Jwt jwtProvider = mock(Jwt.class);
    private final Job job = new Job();
    private NotificationController controller;

    @BeforeEach
    void setUp() {
        controller = new NotificationController(notifications, new NotificationService(notifications), users);
        when(customerA.getId()).thenReturn(1L);
        when(customerB.getId()).thenReturn(2L);
        when(provider.getId()).thenReturn(3L);
        when(jwtA.getSubject()).thenReturn("a@example.com");
        when(jwtB.getSubject()).thenReturn("b@example.com");
        when(jwtProvider.getSubject()).thenReturn("pro@example.com");
        when(users.findByEmail("a@example.com")).thenReturn(Optional.of(customerA));
        when(users.findByEmail("b@example.com")).thenReturn(Optional.of(customerB));
        when(users.findByEmail("pro@example.com")).thenReturn(Optional.of(provider));
        job.setTrade(Trade.PLUMBER);
        job.setTitle("Geyser dripping from valve");
        job.setArea("Midrand");
        job.setStatus(JobStatus.BOOKED);
        when(notifications.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Notification notification(User owner, String title, boolean read) {
        Notification notification = new Notification();
        notification.setUser(owner);
        notification.setJob(job);
        notification.setTradeCategory(Trade.PLUMBER);
        notification.setTitle(title);
        notification.setMessage(title);
        notification.setRead(read);
        return notification;
    }

    @Test
    void listingReturnsOnlyAuthenticatedUsersRows() {
        Notification aFirst = notification(customerA, "A one", false);
        Notification aSecond = notification(customerA, "A two", true);
        Notification bOnly = notification(customerB, "B one", false);
        Notification proOnly = notification(provider, "Pro one", false);
        when(notifications.findByUserOrderByCreatedAtDesc(customerA))
                .thenReturn(List.of(aFirst, aSecond));
        when(notifications.findByUserOrderByCreatedAtDesc(customerB))
                .thenReturn(List.of(bOnly));
        when(notifications.findByUserOrderByCreatedAtDesc(provider))
                .thenReturn(List.of(proOnly));

        List<NotificationResponse> forA = controller.mine(jwtA);
        List<NotificationResponse> forB = controller.mine(jwtB);
        List<NotificationResponse> forPro = controller.mine(jwtProvider);

        assertEquals(List.of("A one", "A two"), forA.stream().map(NotificationResponse::title).toList());
        assertEquals(List.of("B one"), forB.stream().map(NotificationResponse::title).toList());
        assertEquals(List.of("Pro one"), forPro.stream().map(NotificationResponse::title).toList());
    }

    @Test
    void unreadCountReturnsOnlyAuthenticatedUsersCount() {
        when(notifications.countByUserAndReadFalse(customerA)).thenReturn(2L);
        when(notifications.countByUserAndReadFalse(customerB)).thenReturn(5L);
        when(notifications.countByUserAndReadFalse(provider)).thenReturn(0L);

        assertEquals(2L, controller.unreadCount(jwtA).unread());
        assertEquals(5L, controller.unreadCount(jwtB).unread());
        assertEquals(0L, controller.unreadCount(jwtProvider).unread());
    }

    @Test
    void markingAnotherUsersNotificationReadIsNotFoundAndDoesNotSave() {
        Notification otherUsers = notification(customerB, "B one", false);
        when(notifications.findById(any())).thenReturn(Optional.of(otherUsers));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.read(jwtA, 99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertFalse(otherUsers.isRead());
        verify(notifications, never()).save(any());
    }

    @Test
    void markingOwnNotificationReadSucceeds() {
        Notification own = notification(customerA, "A one", false);
        when(notifications.findById(any())).thenReturn(Optional.of(own));

        NotificationResponse response = controller.read(jwtA, 7L);

        assertEquals("A one", response.title());
        org.junit.jupiter.api.Assertions.assertTrue(response.read());
    }

    @Test
    void readAllOnlyMarksAuthenticatedUsersUnreadRows() {
        Notification aUnread = notification(customerA, "A one", false);
        Notification bUnread = notification(customerB, "B one", false);
        when(notifications.findByUserAndReadFalse(customerA)).thenReturn(List.of(aUnread));

        NotificationController.ReadAll result = controller.readAll(jwtA);

        assertEquals(1, result.updated());
        org.junit.jupiter.api.Assertions.assertTrue(aUnread.isRead());
        assertFalse(bUnread.isRead());
    }

    @Test
    void deletingOwnNotificationSucceeds() {
        Notification own = notification(customerA, "A one", false);
        when(notifications.findById(any())).thenReturn(Optional.of(own));

        controller.delete(jwtA, 7L);

        verify(notifications).delete(own);
    }

    @Test
    void deletingAnotherCustomersNotificationIsNotFoundAndDoesNotDelete() {
        Notification otherUsers = notification(customerB, "B one", false);
        when(notifications.findById(any())).thenReturn(Optional.of(otherUsers));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.delete(jwtA, 99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(notifications, never()).delete(any());
    }

    @Test
    void deletingProvidersNotificationIsNotFoundAndDoesNotDelete() {
        Notification providers = notification(provider, "Pro one", false);
        when(notifications.findById(any())).thenReturn(Optional.of(providers));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.delete(jwtA, 99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(notifications, never()).delete(any());
    }

    @Test
    void deleteAllClearsOnlyAuthenticatedUsersRows() {
        when(notifications.deleteByUser(customerA)).thenReturn(2L);

        NotificationController.Deleted result = controller.deleteAll(jwtA);

        assertEquals(2L, result.deleted());
        verify(notifications).deleteByUser(customerA);
        verify(notifications, never()).deleteByUser(customerB);
        verify(notifications, never()).deleteByUser(provider);
        verify(notifications, never()).delete(any());
    }

    @Test
    void providerCanDeleteTheirOwnNotification() {
        Notification own = notification(provider, "Pro one", false);
        when(notifications.findById(any())).thenReturn(Optional.of(own));

        controller.delete(jwtProvider, 7L);

        verify(notifications).delete(own);
    }

    @Test
    void providerDeletingAnotherUsersNotificationIsNotFoundAndDoesNotDelete() {
        Notification otherUsers = notification(customerA, "A one", false);
        when(notifications.findById(any())).thenReturn(Optional.of(otherUsers));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.delete(jwtProvider, 99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(notifications, never()).delete(any());
    }

    @Test
    void providerDeleteAllClearsOnlyProvidersRows() {
        when(notifications.deleteByUser(provider)).thenReturn(3L);

        NotificationController.Deleted result = controller.deleteAll(jwtProvider);

        assertEquals(3L, result.deleted());
        verify(notifications).deleteByUser(provider);
        verify(notifications, never()).deleteByUser(customerA);
        verify(notifications, never()).deleteByUser(customerB);
        verify(notifications, never()).delete(any());
    }
}
