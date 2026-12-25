package io.reflectoring.demo.provider;

import org.springframework.test.util.ReflectionTestUtils;

import io.reflectoring.demo.booking.Booking;
import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;

class VerifiedReviewTest {

    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final ReviewService reviewService = mock(ReviewService.class);
    private final FavoriteProviderRepository favorites = mock(FavoriteProviderRepository.class);

    private ProviderController controller;
    private Jwt jwt;
    private User customer;
    private User otherCustomer;
    private ProviderProfile provider;
    private Job job;
    private Booking booking;

    @BeforeEach
    void setUp() {
        controller = new ProviderController(profiles, users, bookings, storage,
                reviews, reviewService, favorites, 5, 4.5);

        jwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject("cust@example.com")
                .build();

        customer = new User();
        ReflectionTestUtils.setField(customer, "id", 1L);
        customer.setEmail("cust@example.com");
        customer.setFullName("Jane Customer");

        otherCustomer = new User();
        ReflectionTestUtils.setField(otherCustomer, "id", 2L);
        otherCustomer.setEmail("other@example.com");
        otherCustomer.setFullName("Other Customer");

        provider = new ProviderProfile();
        ReflectionTestUtils.setField(provider, "id", 10L);

        job = new Job();
        ReflectionTestUtils.setField(job, "id", 20L);
        job.setCustomer(customer);
        job.setStatus(JobStatus.COMPLETED);

        booking = new Booking();
        ReflectionTestUtils.setField(booking, "id", 30L);
        booking.setProvider(provider);
        booking.setJob(job);

        when(users.findByEmail("cust@example.com")).thenReturn(Optional.of(customer));
        when(profiles.findById(10L)).thenReturn(Optional.of(provider));
        when(bookings.findById(30L)).thenReturn(Optional.of(booking));
    }

    @Test
    void isVerifiedBookingTrueOnlyForCompletedLinkedBooking() {
        Review linkedCompleted = new Review();
        linkedCompleted.setBooking(booking);
        assertTrue(ProviderController.isVerifiedBooking(linkedCompleted));

        job.setStatus(JobStatus.IN_PROGRESS);
        assertFalse(ProviderController.isVerifiedBooking(linkedCompleted));

        Review legacy = new Review();
        legacy.setBooking(null);
        assertFalse(ProviderController.isVerifiedBooking(legacy));

        Booking orphanBooking = new Booking();
        orphanBooking.setJob(null);
        Review orphan = new Review();
        orphan.setBooking(orphanBooking);
        assertFalse(ProviderController.isVerifiedBooking(orphan));
    }

    @Test
    void addReviewRejectsMissingBookingId() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controller.addReview(jwt, 10L, new ReviewRequest(5, "Great", null)));
        assertEquals(BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void addReviewRejectsNonOwningCustomer() {
        job.setCustomer(otherCustomer);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controller.addReview(jwt, 10L, new ReviewRequest(5, "Great", 30L)));
        assertEquals(FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void addReviewRejectsNonCompletedJob() {
        job.setStatus(JobStatus.IN_PROGRESS);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controller.addReview(jwt, 10L, new ReviewRequest(5, "Great", 30L)));
        assertEquals(CONFLICT, ex.getStatusCode());
    }

    @Test
    void addReviewRejectsDuplicateReview() {
        when(reviews.existsByBooking_Id(30L)).thenReturn(true);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controller.addReview(jwt, 10L, new ReviewRequest(5, "Great", 30L)));
        assertEquals(CONFLICT, ex.getStatusCode());
    }

    @Test
    void addReviewReturnsVerifiedBookingTrueForCompletedJob() {
        Review saved = new Review();
        ReflectionTestUtils.setField(saved, "id", 99L);
        saved.setRating(5);
        saved.setComment("Spotless work");
        saved.setCustomer(customer);
        saved.setBooking(booking);
        ReflectionTestUtils.setField(saved, "createdAt", Instant.now());

        when(reviews.existsByBooking_Id(30L)).thenReturn(false);
        when(reviewService.submit(eq(provider), eq(customer), eq(booking), eq(5), any()))
                .thenReturn(saved);

        ReviewResponse response = controller.addReview(jwt, 10L,
                new ReviewRequest(5, "Spotless work", 30L));

        assertTrue(response.verifiedBooking());
        assertEquals(5, response.rating());
        assertEquals("Jane Customer", response.customerName());
    }
}
