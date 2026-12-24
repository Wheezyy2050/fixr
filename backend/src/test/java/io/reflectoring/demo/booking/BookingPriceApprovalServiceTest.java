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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookingPriceApprovalServiceTest {

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final User providerUser = mock(User.class);
    private final User customer = mock(User.class);
    private final ProviderProfile provider = mock(ProviderProfile.class);
    private final Job job = new Job();
    private final Booking booking = new Booking();
    private BookingService service;

    @BeforeEach
    void setUp() {
        service = new BookingService(bookings, mock(JobRepository.class), profiles,
                mock(FileStorageService.class), mock(EntityManager.class), notifications);
        when(provider.getId()).thenReturn(41L);
        when(provider.getUser()).thenReturn(providerUser);
        when(providerUser.getId()).thenReturn(2L);
        when(providerUser.getFullName()).thenReturn("Thandi Pro");
        when(customer.getId()).thenReturn(1L);
        when(customer.getFullName()).thenReturn("Lerato Customer");
        when(profiles.findByUser(providerUser)).thenReturn(Optional.of(provider));
        job.setCustomer(customer);
        job.setTrade(Trade.PLUMBER);
        job.setTitle("Geyser dripping from valve");
        job.setStatus(JobStatus.IN_PROGRESS);
        booking.setProvider(provider);
        booking.setJob(job);
        booking.setStatus(BookingStatus.ACCEPTED);
        when(bookings.findById(anyLong())).thenReturn(Optional.of(booking));
        when(bookings.findByIdForUpdate(anyLong())).thenReturn(Optional.of(booking));
        when(bookings.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void settingPriceSetsPendingAndNotifiesCustomerOnly() {
        Booking saved = service.setPrice(providerUser, 12L, new SetPriceRequest(new BigDecimal("1500"), null));

        assertEquals(AgreedPriceStatus.PENDING, saved.getAgreedPriceStatus());
        assertNull(saved.getPriceDeclineReason());
        assertNull(saved.getPriceRespondedAt());
        verify(notifications).notify(eq(customer), eq(job), eq("Agreed price set"),
                eq("Thandi Pro set a quote of R1 500,00 for Geyser dripping from valve. Open to agree or decline."));
        verify(notifications, never()).notify(eq(providerUser), any(), any(), any());
    }

    @Test
    void updatingPriceSetsPendingAndNotifiesCustomerOnly() {
        booking.setAgreedPrice(new BigDecimal("100.00"));
        booking.setAgreedPriceStatus(AgreedPriceStatus.APPROVED);

        Booking saved = service.setPrice(providerUser, 12L, new SetPriceRequest(new BigDecimal("1500"), null));

        assertEquals(AgreedPriceStatus.PENDING, saved.getAgreedPriceStatus());
        verify(notifications).notify(eq(customer), eq(job), eq("Price updated"),
                eq("Thandi Pro updated the quote to R1 500,00 for Geyser dripping from valve. Open to agree or decline."));
        verify(notifications, never()).notify(eq(providerUser), any(), any(), any());
    }

    @Test
    void customerApprovingSetsApprovedAndNotifiesProviderOnly() {
        booking.setAgreedPrice(new BigDecimal("1500.00"));
        booking.setAgreedPriceStatus(AgreedPriceStatus.PENDING);
        booking.setPriceDeclineReason("Too high");

        Booking saved = service.approvePrice(customer, 12L);

        assertEquals(AgreedPriceStatus.APPROVED, saved.getAgreedPriceStatus());
        assertNull(saved.getPriceDeclineReason());
        assertNotNull(saved.getPriceRespondedAt());
        verify(notifications).notify(eq(providerUser), eq(job), eq("Price approved"),
                eq("Lerato Customer agreed to R1 500,00 for Geyser dripping from valve."));
        verify(notifications, never()).notify(eq(customer), any(), any(), any());
    }

    @Test
    void customerDecliningWithReasonSetsDeclinedAndNotifiesProviderOnly() {
        booking.setAgreedPrice(new BigDecimal("1500.00"));
        booking.setAgreedPriceStatus(AgreedPriceStatus.PENDING);

        Booking saved = service.declinePrice(customer, 12L, "Too high, please check parts");

        assertEquals(AgreedPriceStatus.DECLINED, saved.getAgreedPriceStatus());
        assertEquals("Too high, please check parts", saved.getPriceDeclineReason());
        assertNotNull(saved.getPriceRespondedAt());
        verify(notifications).notify(eq(providerUser), eq(job), eq("Price declined"),
                eq("Lerato Customer declined R1 500,00 for Geyser dripping from valve. Reason: Too high, please check parts"));
        verify(notifications, never()).notify(eq(customer), any(), any(), any());
    }

    @Test
    void wrongUserGetsForbiddenOnApproveAndDecline() {
        booking.setAgreedPrice(new BigDecimal("1500.00"));
        booking.setAgreedPriceStatus(AgreedPriceStatus.PENDING);
        User stranger = mock(User.class);
        when(stranger.getId()).thenReturn(99L);

        ResponseStatusException approveError = assertThrows(ResponseStatusException.class,
                () -> service.approvePrice(stranger, 12L));
        assertEquals(HttpStatus.FORBIDDEN, approveError.getStatusCode());

        ResponseStatusException declineError = assertThrows(ResponseStatusException.class,
                () -> service.declinePrice(stranger, 12L, "No"));
        assertEquals(HttpStatus.FORBIDDEN, declineError.getStatusCode());
        verify(notifications, never()).notify(any(), any(), any(), any());
    }

    @Test
    void approvingOrDecliningWhenUnpricedOrCompletedFailsCleanly() {
        // No price set yet.
        ResponseStatusException unpriced = assertThrows(ResponseStatusException.class,
                () -> service.approvePrice(customer, 12L));
        assertEquals(HttpStatus.BAD_REQUEST, unpriced.getStatusCode());

        booking.setAgreedPrice(new BigDecimal("1500.00"));
        job.setStatus(JobStatus.COMPLETED);

        ResponseStatusException completedApprove = assertThrows(ResponseStatusException.class,
                () -> service.approvePrice(customer, 12L));
        assertEquals(HttpStatus.CONFLICT, completedApprove.getStatusCode());

        ResponseStatusException completedDecline = assertThrows(ResponseStatusException.class,
                () -> service.declinePrice(customer, 12L, "Too late"));
        assertEquals(HttpStatus.CONFLICT, completedDecline.getStatusCode());
    }

    @Test
    void providerUpdatingPriceAfterDeclinedResetsToPendingAndNotifiesCustomerAgain() {
        booking.setAgreedPrice(new BigDecimal("1500.00"));
        booking.setAgreedPriceStatus(AgreedPriceStatus.DECLINED);
        booking.setPriceDeclineReason("Too high");
        booking.setPriceRespondedAt(java.time.Instant.now());

        Booking saved = service.setPrice(providerUser, 12L, new SetPriceRequest(new BigDecimal("1200"), null));

        assertEquals(AgreedPriceStatus.PENDING, saved.getAgreedPriceStatus());
        assertNull(saved.getPriceDeclineReason());
        assertNull(saved.getPriceRespondedAt());
        assertTrue(saved.getAgreedPrice().compareTo(new BigDecimal("1200.00")) == 0);
        verify(notifications).notify(eq(customer), eq(job), eq("Price updated"),
                eq("Thandi Pro updated the quote to R1 200,00 for Geyser dripping from valve. Open to agree or decline."));
        verify(notifications, never()).notify(eq(providerUser), any(), any(), any());
    }
}
