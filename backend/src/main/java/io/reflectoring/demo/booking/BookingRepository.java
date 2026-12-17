package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByJobCustomerOrderByCreatedAtDesc(User customer);

    List<Booking> findByProviderOrderByCreatedAtDesc(ProviderProfile provider);

    boolean existsByJobAndProviderAndStatusIn(Job job, ProviderProfile provider,
                                              Collection<BookingStatus> statuses);
}