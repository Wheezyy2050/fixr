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

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BookingNotificationServiceTest {

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final JobRepository jobs = mock(JobRepository.class);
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
        service = new BookingService(bookings, jobs, profiles,
                mock(FileStorageService.class), mock(EntityManager.class), notifications);
        when(provider.getId()).thenReturn(41L);
        when(provider.getUser()).thenReturn(providerUser);
        when(customer.getId()).thenReturn(1L);
        when(providerUser.getId()).thenReturn(2L);
        when(profiles.findByUser(providerUser)).thenReturn(Optional.of(provider));
        job.setCustomer(customer);
        job.setTrade(Trade.PLUMBER);
        job.setTitle("Geyser dripping from valve");
        job.setStatus(JobStatus.BOOKED);
        booking.setProvider(provider);
        booking.setJob(job);
        booking.setStatus(BookingStatus.ACCEPTED);
        when(bookings.findByIdForUpdate(anyLong())).thenReturn(Optional.of(booking));
        when(bookings.findById(anyLong())).thenReturn(Optional.of(booking));
        when(bookings.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void verifyNeverNotifiesProviderUser() {
        verify(notifications, never()).notify(eq(providerUser), any(), anyString(), anyString());
    }

    private void verifyNeverNotifiesCustomer() {
        verify(notifications, never()).notify(eq(customer), any(), anyString(), anyString());
    }

    @Test
    void notifiesCustomerWhenPriceIsSet() {
        service.setPrice(providerUser, 12L, new SetPriceRequest(new BigDecimal("1500"), null));

        verify(notifications).notify(eq(customer), eq(job), eq("Agreed price set"),
                contains("R1 500,00 for Geyser dripping from valve"));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void notifiesCustomerWhenPriceIsUpdated() {
        booking.setAgreedPrice(new BigDecimal("100.00"));

        service.setPrice(providerUser, 12L, new SetPriceRequest(new BigDecimal("1500"), null));

        verify(notifications).notify(eq(customer), eq(job), eq("Price updated"),
                contains("updated the quote to R1 500,00 for Geyser dripping from valve. Open to agree or decline."));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void onTheWayNotificationIncludesOptionalEtaOnlyWhenProvided() {
        service.updateStatus(providerUser, 12L, JobStatus.ON_THE_WAY, "20 minutes");
        verify(notifications).notify(eq(customer), eq(job), eq("Provider on the way"),
                contains("ETA: 20 minutes"));
        verifyNeverNotifiesProviderUser();

        clearInvocations(notifications);
        service.updateStatus(providerUser, 12L, JobStatus.ON_THE_WAY, null);
        verify(notifications).notify(eq(customer), eq(job), eq("Provider on the way"),
                argThat(message -> !message.contains("ETA:")));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void inProgressAndCompletedStatusUpdatesNotifyCustomer() {
        service.updateStatus(providerUser, 12L, JobStatus.IN_PROGRESS, null);
        verify(notifications).notify(eq(customer), eq(job), eq("Work started"), contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();

        clearInvocations(notifications);
        booking.getCompletionPhotos().add("completion.jpg");
        service.updateStatus(providerUser, 12L, JobStatus.COMPLETED, null);
        verify(notifications).notify(eq(customer), eq(job), eq("Job completed"), contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void completionPinFlowAlsoNotifiesCustomer() {
        service.complete(providerUser, 12L, "123456", null);

        verify(notifications).notify(eq(customer), eq(job), eq("Job completed"), contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void completingBookingClearsProviderWorkflowNotificationsButKeepsReviewAndCustomerNotice() {
        service.complete(providerUser, 12L, "123456", null);

        /* The customer's completion notification is sent so they can rate. */
        verify(notifications).notify(eq(customer), eq(job), eq("Job completed"), contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
        /* Stale provider workflow notifications for this job are cleared. */
        verify(notifications).clearWorkflowNotificationsFor(eq(providerUser), eq(job));
    }

    @Test
    void directBookingRequestNotifiesTargetedProviderOnly() {
        job.setStatus(JobStatus.OPEN);
        when(jobs.findById(anyLong())).thenReturn(Optional.of(job));
        when(profiles.findById(anyLong())).thenReturn(Optional.of(provider));
        when(provider.offers(Trade.PLUMBER)).thenReturn(true);

        service.create(customer, new BookingRequest(9L, 41L, "Please help", List.of(), List.of(), null));

        verify(notifications).notify(eq(providerUser), eq(job), eq("New booking request"),
                contains(job.getTitle()));
        verifyNeverNotifiesCustomer();
    }

    @Test
    void providerAcceptingDirectRequestNotifiesCustomerOnly() {
        booking.setStatus(BookingStatus.PENDING);
        job.setStatus(JobStatus.OPEN);
        /* The mock job has no id, so the lookup argument is null. */
        when(jobs.findByIdForUpdate(isNull())).thenReturn(Optional.of(job));

        service.respond(providerUser, 12L, true);

        verify(notifications).notify(eq(customer), eq(job), eq("Provider accepted your job"),
                contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void providerDecliningDirectRequestNotifiesCustomerOnly() {
        booking.setStatus(BookingStatus.PENDING);

        service.respond(providerUser, 12L, false);

        verify(notifications).notify(eq(customer), eq(job), eq("Request declined"),
                contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void providerQuoteNotifiesCustomerOnly() {
        booking.setStatus(BookingStatus.PENDING);

        service.quote(providerUser, 12L, new QuoteRequest(
                new BigDecimal("500"), new BigDecimal("800"), new BigDecimal("200"),
                "Tomorrow morning", List.of(), List.of(), null));

        verify(notifications).notify(eq(customer), eq(job), eq("Quote received"),
                contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void providerAcceptingOpenJobNotifiesCustomerOnly() {
        job.setStatus(JobStatus.OPEN);
        when(jobs.findByIdForUpdate(anyLong())).thenReturn(Optional.of(job));
        when(provider.offers(Trade.PLUMBER)).thenReturn(true);

        service.applyToOpenJob(providerUser, new OpenJobApplyRequest(
                9L, OpenJobApplyRequest.ApplyMode.ACCEPT, null, null, null, null, null,
                List.of(), List.of(), null));

        verify(notifications).notify(eq(customer), eq(job), eq("Provider accepted your job"),
                contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void providerQuotingOpenJobNotifiesCustomerOnly() {
        job.setStatus(JobStatus.OPEN);
        when(jobs.findByIdForUpdate(anyLong())).thenReturn(Optional.of(job));
        when(provider.offers(Trade.PLUMBER)).thenReturn(true);

        service.applyToOpenJob(providerUser, new OpenJobApplyRequest(
                9L, OpenJobApplyRequest.ApplyMode.QUOTE, null,
                new BigDecimal("500"), new BigDecimal("800"), new BigDecimal("200"),
                "Tomorrow morning", List.of(), List.of(), null));

        verify(notifications).notify(eq(customer), eq(job), eq("Quote received"),
                contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }

    @Test
    void customerAcceptingQuoteNotifiesProviderOnly() {
        booking.setStatus(BookingStatus.QUOTED);

        service.acceptQuote(customer, 12L);

        verify(notifications).notify(eq(providerUser), eq(job), eq("Quote accepted"),
                contains(job.getTitle()));
        verifyNeverNotifiesCustomer();
    }

    @Test
    void customerDecliningQuoteNotifiesProviderOnly() {
        booking.setStatus(BookingStatus.QUOTED);

        service.declineQuote(customer, 12L);

        verify(notifications).notify(eq(providerUser), eq(job), eq("Quote declined"),
                contains(job.getTitle()));
        verifyNeverNotifiesCustomer();
    }

    @Test
    void customerCancellingNotifiesProviderOnly() {
        service.cancel(customer, 12L, "Plans changed");

        verify(notifications).notify(eq(providerUser), eq(job), eq("Booking cancelled"),
                contains(job.getTitle()));
        verifyNeverNotifiesCustomer();
    }

    @Test
    void providerCancellingNotifiesCustomerOnly() {
        service.cancel(providerUser, 12L, "Cannot make it");

        verify(notifications).notify(eq(customer), eq(job), eq("Booking cancelled by provider"),
                contains(job.getTitle()));
        verifyNeverNotifiesProviderUser();
    }
}
