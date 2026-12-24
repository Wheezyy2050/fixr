package io.reflectoring.demo.provider;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    List<Review> findByProviderOrderByCreatedAtDesc(ProviderProfile provider);
    Optional<Review> findByBooking_Id(Long bookingId);
    boolean existsByBooking_Id(Long bookingId);
}
