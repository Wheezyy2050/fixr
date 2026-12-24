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
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingPriceServiceTest {

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final User owner = mock(User.class);
    private final ProviderProfile assignedProvider = mock(ProviderProfile.class);
    private final Booking booking = new Booking();
    private final Job job = new Job();
    private BookingService service;

    @BeforeEach
    void setUp() {
        service = new BookingService(bookings, mock(JobRepository.class), profiles,
                mock(FileStorageService.class), mock(EntityManager.class), mock(NotificationService.class));
        when(assignedProvider.getId()).thenReturn(41L);
        when(profiles.findByUser(owner)).thenReturn(Optional.of(assignedProvider));
        booking.setProvider(assignedProvider);
        booking.setJob(job);
        booking.setStatus(BookingStatus.ACCEPTED);
        job.setStatus(JobStatus.IN_PROGRESS);
        when(bookings.findByIdForUpdate(7L)).thenReturn(Optional.of(booking));
        when(bookings.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void providerCanSetAndUpdatePriceOnAnActiveBooking() {
        booking.setAgreedPrice(new BigDecimal("100.00"));
        booking.setAgreedPriceNote("Initial estimate");

        Booking saved = service.setPrice(owner, 7L,
                new SetPriceRequest(new BigDecimal("249.50"), "Call-out, labor and parts"));

        assertEquals(new BigDecimal("249.50"), saved.getAgreedPrice());
        assertEquals("Call-out, labor and parts", saved.getAgreedPriceNote());
    }

    @Test
    void nonOwnerIsForbiddenFromSettingPrice() {
        User otherUser = mock(User.class);
        ProviderProfile otherProvider = mock(ProviderProfile.class);
        when(otherProvider.getId()).thenReturn(42L);
        when(profiles.findByUser(otherUser)).thenReturn(Optional.of(otherProvider));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.setPrice(otherUser, 7L, new SetPriceRequest(new BigDecimal("50.00"), null)));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    }

    @Test
    void completedBookingPriceIsLocked() {
        job.setStatus(JobStatus.COMPLETED);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.setPrice(owner, 7L, new SetPriceRequest(new BigDecimal("50.00"), null)));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    @Test
    void negativePriceIsRejectedAsBadRequest() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.setPrice(owner, 7L, new SetPriceRequest(new BigDecimal("-1.00"), null)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }
}
