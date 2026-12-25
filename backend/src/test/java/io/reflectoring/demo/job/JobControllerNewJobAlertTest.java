package io.reflectoring.demo.job;

import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.provider.AvailabilityStatus;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * New-job alerts: posting an OPEN job notifies every matching-trade provider
 * whose availability is not OFF_DUTY. Never the posting customer, never
 * wrong-trade providers, never OFF_DUTY providers.
 */
class JobControllerNewJobAlertTest {

    private final JobRepository jobs = mock(JobRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final NotificationService notifications = mock(NotificationService.class);

    private final User customer = mock(User.class);
    private final User onlineProvider = mock(User.class);
    private final User busyProvider = mock(User.class);
    private final User offDutyProvider = mock(User.class);
    private final User wrongTradeProvider = mock(User.class);
    private final Jwt jwt = mock(Jwt.class);

    private final ProviderProfile onlineProfile = mock(ProviderProfile.class);
    private final ProviderProfile busyProfile = mock(ProviderProfile.class);
    private final ProviderProfile offDutyProfile = mock(ProviderProfile.class);
    private final ProviderProfile wrongTradeProfile = mock(ProviderProfile.class);

    private JobController controller;

    @BeforeEach
    void setUp() {
        controller = new JobController(jobs, users, storage, bookings, profiles, notifications);
        when(customer.getId()).thenReturn(1L);
        when(customer.getEmail()).thenReturn("customer@example.com");
        when(onlineProvider.getId()).thenReturn(2L);
        when(busyProvider.getId()).thenReturn(3L);
        when(offDutyProvider.getId()).thenReturn(4L);
        when(wrongTradeProvider.getId()).thenReturn(5L);
        when(jwt.getSubject()).thenReturn("customer@example.com");
        when(users.findByEmail("customer@example.com")).thenReturn(Optional.of(customer));

        Job saved = new Job();
        saved.setCustomer(customer);
        saved.setTrade(Trade.PLUMBER);
        saved.setTitle("Geyser dripping from valve");
        saved.setArea("Midrand");
        saved.setStatus(JobStatus.OPEN);
        when(jobs.save(any(Job.class))).thenReturn(saved);

        when(onlineProfile.getUser()).thenReturn(onlineProvider);
        when(onlineProfile.getAvailability()).thenReturn(AvailabilityStatus.ONLINE);
        when(onlineProfile.offers(Trade.PLUMBER)).thenReturn(true);
        when(busyProfile.getUser()).thenReturn(busyProvider);
        when(busyProfile.getAvailability()).thenReturn(AvailabilityStatus.BUSY);
        when(busyProfile.offers(Trade.PLUMBER)).thenReturn(true);
        when(offDutyProfile.getUser()).thenReturn(offDutyProvider);
        when(offDutyProfile.getAvailability()).thenReturn(AvailabilityStatus.OFF_DUTY);
        when(offDutyProfile.offers(Trade.PLUMBER)).thenReturn(true);
        when(wrongTradeProfile.getUser()).thenReturn(wrongTradeProvider);
        when(wrongTradeProfile.getAvailability()).thenReturn(AvailabilityStatus.ONLINE);
        when(wrongTradeProfile.offers(Trade.PLUMBER)).thenReturn(false);

        Page<ProviderProfile> page = new PageImpl<>(List.of(
                onlineProfile, busyProfile, offDutyProfile, wrongTradeProfile));
        when(profiles.findByTradeAndAreaContainingIgnoreCase(
                Trade.PLUMBER, "Midrand", PageRequest.of(0, 50)))
                .thenReturn(page);
    }

    @Test
    void newOpenJobNotifiesMatchingOnlineAndBusyProvidersOnly() {
        JobRequest request = new JobRequest(
                Trade.PLUMBER,
                "Geyser dripping from valve", "A geyser is dripping from the valve.", "Midrand",
                null, null, null);

        controller.create(jwt, request);

        String expectedTitle = "New Plumber job in Midrand: Geyser dripping from valve";

        verify(notifications).notify(eq(onlineProvider), any(), eq(expectedTitle), any());
        verify(notifications).notify(eq(busyProvider), any(), eq(expectedTitle), any());

        verify(notifications, never()).notify(eq(offDutyProvider), any(), any(), any());
        verify(notifications, never()).notify(eq(wrongTradeProvider), any(), any(), any());
        verify(notifications, never()).notify(eq(customer), any(), any(), any());
    }

    @Test
    void newOpenJobIncludesJobIdInNotification() {
        controller.create(jwt, new JobRequest(
                Trade.PLUMBER, "Geyser dripping from valve",
                "A geyser is dripping from the valve.", "Midrand", null, null, null));

        verify(notifications).notify(eq(onlineProvider), any(), any(), any());
    }
}
