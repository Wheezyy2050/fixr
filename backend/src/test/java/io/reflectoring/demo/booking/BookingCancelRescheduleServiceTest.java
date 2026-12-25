package io.reflectoring.demo.booking;

import org.springframework.test.util.ReflectionTestUtils;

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
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;

class BookingCancelRescheduleServiceTest {

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final NotificationService notifications = mock(NotificationService.class);

    private BookingService service;
    private User customer;
    private User providerUser;
    private ProviderProfile provider;
    private Job job;
    private Booking booking;

    @BeforeEach
    void setUp() {
        service = new BookingService(bookings, jobs, profiles, storage, entityManager, notifications);

        customer = new User();
        ReflectionTestUtils.setField(customer, "id", 1L);
        customer.setFullName("Jane Customer");
        customer.setEmail("cust@example.com");

        providerUser = new User();
        ReflectionTestUtils.setField(providerUser, "id", 2L);
        providerUser.setFullName("Sam Plumber");
        providerUser.setEmail("pro@example.com");

        provider = new ProviderProfile();
        ReflectionTestUtils.setField(provider, "id", 10L);
        provider.setUser(providerUser);

        job = new Job();
        ReflectionTestUtils.setField(job, "id", 20L);
        job.setTitle("Fix leaking tap");
        job.setCustomer(customer);
        job.setStatus(JobStatus.BOOKED);

        booking = new Booking();
        ReflectionTestUtils.setField(booking, "id", 30L);
        booking.setJob(job);
        booking.setProvider(provider);
        booking.setStatus(BookingStatus.ACCEPTED);

        when(bookings.findById(30L)).thenReturn(Optional.of(booking));
        when(bookings.findByIdForUpdate(30L)).thenReturn(Optional.of(booking));
        when(profiles.findByUser(providerUser)).thenReturn(Optional.of(provider));
        when(bookings.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobs.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void customerCancelClosesAcceptedJobAndRecordsActor() {
        Booking cancelled = service.cancel(customer, 30L, "Scheduling changed");

        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertEquals(JobStatus.CANCELLED, job.getStatus());
        assertEquals("CUSTOMER", cancelled.getCancelledBy());
        assertEquals("Scheduling changed", cancelled.getCancellationReason());
        assertNotNull(cancelled.getCancelledAt());
    }

    @Test
    void cancelPendingReopensJobWhenNoOtherActiveBookingRemains() {
        booking.setStatus(BookingStatus.PENDING);
        job.setStatus(JobStatus.OPEN);
        when(bookings.existsByJobAndStatusIn(job,
                List.of(BookingStatus.PENDING, BookingStatus.QUOTED, BookingStatus.ACCEPTED)))
                .thenReturn(false);

        Booking cancelled = service.cancel(customer, 30L, "No longer needed");

        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertEquals(JobStatus.OPEN, job.getStatus());
    }

    @Test
    void cancelRejectsCompletedJob() {
        job.setStatus(JobStatus.COMPLETED);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.cancel(customer, 30L, "Too late"));
        assertEquals(CONFLICT, ex.getStatusCode());
    }

    @Test
    void cancelRejectsAlreadyCancelledBooking() {
        booking.setStatus(BookingStatus.CANCELLED);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.cancel(customer, 30L, "Again"));
        assertEquals(CONFLICT, ex.getStatusCode());
    }

    @Test
    void reopenClearsCancelledByAndRestoresPending() {
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledBy("CUSTOMER");
        booking.setCancellationReason("Old");
        job.setStatus(JobStatus.CANCELLED);

        Booking reopened = service.reopen(customer, 30L);

        assertEquals(BookingStatus.PENDING, reopened.getStatus());
        assertEquals(JobStatus.OPEN, job.getStatus());
        assertNull(reopened.getCancelledBy());
        assertNull(reopened.getCancellationReason());
    }

    @Test
    void providerRescheduleAndCustomerApproveUpdatesEta() {
        Instant future = Instant.now().plus(2, ChronoUnit.DAYS);

        Booking requested = service.requestReschedule(providerUser, 30L, future, "Waiting for part");
        assertEquals(RescheduleStatus.PENDING, requested.getRescheduleStatus());
        assertEquals(future, requested.getRescheduleRequestedFor());
        assertEquals("Waiting for part", requested.getRescheduleNote());

        Booking approved = service.approveReschedule(customer, 30L);
        assertEquals(RescheduleStatus.APPROVED, approved.getRescheduleStatus());
        assertNotNull(approved.getRescheduleRespondedAt());
        assertNotNull(approved.getEta());
    }

    @Test
    void providerRescheduleRejectsPastDateAndDuplicatePending() {
        Instant past = Instant.now().minus(1, ChronoUnit.HOURS);
        ResponseStatusException pastEx = assertThrows(ResponseStatusException.class,
                () -> service.requestReschedule(providerUser, 30L, past, null));
        assertEquals(BAD_REQUEST, pastEx.getStatusCode());

        Instant future = Instant.now().plus(2, ChronoUnit.DAYS);
        service.requestReschedule(providerUser, 30L, future, null);

        ResponseStatusException dupEx = assertThrows(ResponseStatusException.class,
                () -> service.requestReschedule(providerUser, 30L, future.plus(1, ChronoUnit.DAYS), null));
        assertEquals(CONFLICT, dupEx.getStatusCode());
    }

    @Test
    void customerDeclineRescheduleMarksDeclined() {
        Instant future = Instant.now().plus(2, ChronoUnit.DAYS);
        service.requestReschedule(providerUser, 30L, future, null);

        Booking declined = service.declineReschedule(customer, 30L, "Out of town");
        assertEquals(RescheduleStatus.DECLINED, declined.getRescheduleStatus());
        assertNotNull(declined.getRescheduleRespondedAt());
    }

    @Test
    void rescheduleRejectsCompletedJob() {
        job.setStatus(JobStatus.COMPLETED);
        Instant future = Instant.now().plus(2, ChronoUnit.DAYS);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.requestReschedule(providerUser, 30L, future, null));
        assertEquals(CONFLICT, ex.getStatusCode());
    }
}
