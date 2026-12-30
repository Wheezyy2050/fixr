package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/*
 * fixr.verification.required-for-jobs gates requireTradeReady on the
 * open-job apply path. Off (default): an unverified high-risk-trade
 * provider with a matching trade can accept and quote. On: blocked 403.
 */
class BookingTradeVerificationGateTest {

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final User providerUser = mock(User.class);
    private final User customer = mock(User.class);
    private final ProviderProfile provider = mock(ProviderProfile.class);
    private final Job job = new Job();

    @BeforeEach
    void setUp() {
        when(provider.getId()).thenReturn(41L);
        when(provider.getUser()).thenReturn(providerUser);
        when(customer.getId()).thenReturn(1L);
        when(providerUser.getId()).thenReturn(2L);
        when(profiles.findByUser(providerUser)).thenReturn(Optional.of(provider));
        when(provider.offers(Trade.PLUMBER)).thenReturn(true);
        when(provider.needsTradeVerification(Trade.PLUMBER)).thenReturn(true);
        when(provider.hasExpiredTradeVerification(Trade.PLUMBER)).thenReturn(false);

        job.setCustomer(customer);
        job.setTrade(Trade.PLUMBER);
        job.setTitle("Geyser dripping from valve");
        job.setStatus(JobStatus.OPEN);
        when(jobs.findByIdForUpdate(anyLong())).thenReturn(Optional.of(job));
        when(bookings.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private BookingService serviceWithVerificationRequired(boolean required) {
        return new BookingService(bookings, jobs, profiles,
                mock(FileStorageService.class), mock(EntityManager.class), notifications, required);
    }

    private OpenJobApplyRequest acceptRequest() {
        return new OpenJobApplyRequest(
                9L, OpenJobApplyRequest.ApplyMode.ACCEPT, null, null, null, null, null,
                List.of(), List.of(), null);
    }

    private OpenJobApplyRequest quoteRequest() {
        return new OpenJobApplyRequest(
                9L, OpenJobApplyRequest.ApplyMode.QUOTE, null,
                new BigDecimal("500"), new BigDecimal("800"), new BigDecimal("200"),
                "Tomorrow morning", List.of(), List.of(), null);
    }

    @Test
    void unverifiedProviderCanAcceptWhenEnforcementOff() {
        Booking booking = serviceWithVerificationRequired(false)
                .applyToOpenJob(providerUser, acceptRequest());

        assertEquals(BookingStatus.ACCEPTED, booking.getStatus());
        assertEquals(JobStatus.BOOKED, job.getStatus());
    }

    @Test
    void unverifiedProviderCanQuoteWhenEnforcementOff() {
        Booking booking = serviceWithVerificationRequired(false)
                .applyToOpenJob(providerUser, quoteRequest());

        assertEquals(BookingStatus.QUOTED, booking.getStatus());
        assertEquals(JobStatus.QUOTED, job.getStatus());
    }

    @Test
    void unverifiedProviderBlockedFromAcceptingWhenEnforcementOn() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> serviceWithVerificationRequired(true).applyToOpenJob(providerUser, acceptRequest()));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains(
                "Complete Plumber verification before accepting this job or sending a quote."));
        assertFalse(ex.getReason().contains("Profile"));
    }

    @Test
    void unverifiedProviderBlockedFromQuotingWhenEnforcementOn() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> serviceWithVerificationRequired(true).applyToOpenJob(providerUser, quoteRequest()));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains(
                "Complete Plumber verification before accepting this job or sending a quote."));
        assertFalse(ex.getReason().contains("Profile"));
    }

    @Test
    void expiredProviderBlockedWithRenewalWordingWhenEnforcementOn() {
        when(provider.hasExpiredTradeVerification(Trade.PLUMBER)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> serviceWithVerificationRequired(true).applyToOpenJob(providerUser, acceptRequest()));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason().contains(
                "Your Plumber verification has expired. Renew your verification"
                        + " before accepting this job or sending a quote."));
        assertFalse(ex.getReason().contains("Profile"));
    }
}
