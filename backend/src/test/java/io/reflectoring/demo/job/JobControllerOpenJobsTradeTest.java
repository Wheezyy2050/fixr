package io.reflectoring.demo.job;

import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Open-jobs board: a provider only ever sees OPEN jobs in their own registered
 * trades. Never other trades, not even with no filter, an empty filter, or a
 * trade they do not belong to. Multi-trade providers see jobs across all of
 * their registered trades and zero outside them.
 */
class JobControllerOpenJobsTradeTest {

    private final JobRepository jobs = mock(JobRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final NotificationService notifications = mock(NotificationService.class);

    private final User plumber = mock(User.class);
    private final User multiTrade = mock(User.class);
    private final User customer = mock(User.class);
    private final Jwt plumberJwt = mock(Jwt.class);
    private final Jwt multiTradeJwt = mock(Jwt.class);

    private final ProviderProfile plumberProfile = mock(ProviderProfile.class);
    private final ProviderProfile multiTradeProfile = mock(ProviderProfile.class);

    private final List<Job> allJobs = new ArrayList<>();
    private JobController controller;

    @BeforeEach
    void setUp() {
        controller = new JobController(jobs, users, storage, bookings, profiles, notifications);
        when(plumber.getId()).thenReturn(10L);
        when(plumber.getEmail()).thenReturn("plumber@example.com");
        when(multiTrade.getId()).thenReturn(11L);
        when(multiTrade.getEmail()).thenReturn("multitrade@example.com");
        when(customer.getId()).thenReturn(20L);
        when(customer.getEmail()).thenReturn("customer@example.com");
        when(plumberJwt.getSubject()).thenReturn("plumber@example.com");
        when(multiTradeJwt.getSubject()).thenReturn("multitrade@example.com");
        when(users.findByEmail("plumber@example.com")).thenReturn(Optional.of(plumber));
        when(users.findByEmail("multitrade@example.com")).thenReturn(Optional.of(multiTrade));
        when(users.findByEmail("customer@example.com")).thenReturn(Optional.of(customer));

        when(bookings.findByProviderOrderByCreatedAtDesc(plumberProfile)).thenReturn(List.of());
        when(bookings.findByProviderOrderByCreatedAtDesc(multiTradeProfile)).thenReturn(List.of());

        allJobs.clear();
        allJobs.add(openJob(Trade.PLUMBER, "Geyser dripping"));
        allJobs.add(openJob(Trade.ELECTRICIAN, "Socket fault"));
        allJobs.add(openJob(Trade.CARPENTER, "Cabinet install"));

        /* The repository is trade-scoped: it only returns OPEN jobs in the requested trades. */
        when(jobs.findByStatusAndTradeInOrderByCreatedAtDesc(eq(JobStatus.OPEN), any()))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    Collection<Trade> requested = (Collection<Trade>) invocation.getArgument(1);
                    List<Job> matching = new ArrayList<>();
                    for (Job job : allJobs) {
                        if (requested.contains(job.getTrade())) {
                            matching.add(job);
                        }
                    }
                    return matching;
                });
    }

    private Job openJob(Trade trade, String title) {
        Job job = new Job();
        job.setCustomer(customer);
        job.setTrade(trade);
        job.setTitle(title);
        job.setDescription("A job.");
        job.setArea("Midrand");
        job.setLocation(-26.0, 28.0);
        job.setStatus(JobStatus.OPEN);
        return job;
    }

    @Test
    void openWithNoFilterReturnsOnlyTheProvidersRegisteredTrade() {
        when(profiles.findByUser(plumber)).thenReturn(Optional.of(plumberProfile));
        when(plumberProfile.getTrades()).thenReturn(List.of(Trade.PLUMBER));
        when(plumberProfile.getLatitude()).thenReturn(-26.0);
        when(plumberProfile.getLongitude()).thenReturn(28.0);

        List<OpenJobResponse> result = controller.open(plumberJwt, null);

        assertEquals(1, result.size());
        assertEquals(Trade.PLUMBER, result.get(0).trade());
        assertEquals("Geyser dripping", result.get(0).title());
    }

    @Test
    void openReturnsEmptyWhenProviderRequestsATradeTheyDoNotBelongTo() {
        when(profiles.findByUser(plumber)).thenReturn(Optional.of(plumberProfile));
        when(plumberProfile.getTrades()).thenReturn(List.of(Trade.PLUMBER));

        List<OpenJobResponse> result = controller.open(plumberJwt, List.of(Trade.ELECTRICIAN));

        assertEquals(0, result.size());
    }

    @Test
    void openWithAllAndEmptyFiltersReturnsOnlyProvidersTrades() {
        when(profiles.findByUser(plumber)).thenReturn(Optional.of(plumberProfile));
        when(plumberProfile.getTrades()).thenReturn(List.of(Trade.PLUMBER));
        when(plumberProfile.getLatitude()).thenReturn(-26.0);
        when(plumberProfile.getLongitude()).thenReturn(28.0);

        /* Explicitly requesting every trade collapses to the provider's own trades. */
        List<OpenJobResponse> all = controller.open(plumberJwt, List.of(Trade.values()));
        assertEquals(1, all.size());
        assertEquals(Trade.PLUMBER, all.get(0).trade());

        /* An empty filter means the provider's own trades. */
        List<OpenJobResponse> empty = controller.open(plumberJwt, List.of());
        assertEquals(1, empty.size());
        assertEquals(Trade.PLUMBER, empty.get(0).trade());
    }

    @Test
    void multiTradeProviderGetsJobsAcrossTheirTradesOnly() {
        when(profiles.findByUser(multiTrade)).thenReturn(Optional.of(multiTradeProfile));
        when(multiTradeProfile.getTrades()).thenReturn(List.of(Trade.PLUMBER, Trade.CARPENTER));
        when(multiTradeProfile.getLatitude()).thenReturn(-26.0);
        when(multiTradeProfile.getLongitude()).thenReturn(28.0);

        List<OpenJobResponse> result = controller.open(multiTradeJwt, null);

        assertEquals(2, result.size());
        assertEquals(List.of(Trade.PLUMBER, Trade.CARPENTER),
                result.stream().map(OpenJobResponse::trade).toList());
    }
}
