package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import org.springframework.web.server.ResponseStatusException;

/**
 * Provider release/withdraw: releasing an active unanswered booking cancels it
 * (never hard-delete), reopens an open-board parent job to OPEN when no other
 * active booking remains, and notifies ONLY the customer (never the provider).
 */
class BookingReleaseServiceTest {

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final NotificationService notifications = mock(NotificationService.class);

    private final User providerUser = mock(User.class);
    private final User otherProviderUser = mock(User.class);
    private final User customer = mock(User.class);
    private final ProviderProfile provider = mock(ProviderProfile.class);
    private final ProviderProfile otherProvider = mock(ProviderProfile.class);
    private final Job job = new Job();
    private final Booking booking = new Booking();

    private BookingService service;

    @BeforeEach
    void setUp() {
        service = new BookingService(bookings, jobs, profiles, storage, entityManager, notifications);
        when(provider.getId()).thenReturn(41L);
        when(provider.getUser()).thenReturn(providerUser);
        when(providerUser.getId()).thenReturn(2L);
        when(otherProvider.getId()).thenReturn(42L);
        when(otherProvider.getUser()).thenReturn(otherProviderUser);
        when(otherProviderUser.getId()).thenReturn(3L);
        when(customer.getId()).thenReturn(1L);

        job.setCustomer(customer);
        job.setTrade(io.reflectoring.demo.provider.Trade.PLUMBER);
        job.setTitle("Geyser dripping from valve");
        job.setArea("Midrand");
        job.setStatus(JobStatus.OPEN);

        booking.setProvider(provider);
        booking.setJob(job);
        booking.setStatus(BookingStatus.PENDING);

        when(profiles.findByUser(providerUser)).thenReturn(Optional.of(provider));
        when(profiles.findByUser(otherProviderUser)).thenReturn(Optional.of(otherProvider));
        when(bookings.findById(any(Long.class))).thenReturn(Optional.of(booking));
        when(bookings.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jobs.save(any(Job.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bookings.existsByJobAndStatusIn(any(), any())).thenReturn(false);
    }

    @Test
    void releasingPendingBookingCancelsItReopensJobAndNotifiesOnlyCustomer() {
        when(bookings.existsByJobAndStatusIn(eq(job), any())).thenReturn(false);

        Booking released = service.release(providerUser, 12L, "Customer did not respond");

        assertEquals(BookingStatus.CANCELLED, released.getStatus());
        assertEquals("Customer did not respond", released.getCancellationReason());
        assertEquals(JobStatus.OPEN, job.getStatus());

        verify(notifications).notify(eq(customer), eq(job),
                eq("Your provider released Geyser dripping from valve"),
                argThat((String message) ->
                        message.contains("Your provider released Geyser dripping from valve — "
                                + "Customer did not respond. Your job is open again.")));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void releasingWithoutReasonDefaultsToNoResponseYet() {
        service.release(providerUser, 12L, null);

        verify(notifications).notify(eq(customer), any(),
                eq("Your provider released Geyser dripping from valve"),
                argThat((String message) ->
                        message.contains("Your provider released Geyser dripping from valve — "
                                + "no response yet. Your job is open again.")));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void releasingKeepsJobOpenWhenOtherActiveBookingExists() {
        when(bookings.existsByJobAndStatusIn(eq(job), any())).thenReturn(true);

        service.release(providerUser, 12L, "Too slow");

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(JobStatus.OPEN, job.getStatus());
        verify(jobs, never()).save(job);
    }

    @Test
    void nonOwnerProviderGets403() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.release(otherProviderUser, 12L, "Not mine"));

        assertEquals(FORBIDDEN, ex.getStatusCode());
        verify(notifications, never()).notify(any(), any(), anyString(), anyString());
    }

    @Test
    void releasingCompletedBookingGets409() {
        booking.setStatus(BookingStatus.ACCEPTED);
        job.setStatus(JobStatus.COMPLETED);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.release(providerUser, 12L, "Too late"));

        assertEquals(CONFLICT, ex.getStatusCode());
        verify(notifications, never()).notify(any(), any(), anyString(), anyString());
    }

    @Test
    void releasingCancelledBookingGets409() {
        booking.setStatus(BookingStatus.CANCELLED);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.release(providerUser, 12L, "Already cancelled"));

        assertEquals(CONFLICT, ex.getStatusCode());
        verify(notifications, never()).notify(any(), any(), anyString(), anyString());
    }

    @Test
    void releasingDeclinedBookingGets409() {
        booking.setStatus(BookingStatus.DECLINED);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.release(providerUser, 12L, "Already declined"));

        assertEquals(CONFLICT, ex.getStatusCode());
        verify(notifications, never()).notify(any(), any(), anyString(), anyString());
    }

    private void verifyNeverNotifiesProviderUser() {
        verify(notifications, never()).notify(eq(providerUser), any(), anyString(), anyString());
    }
}
