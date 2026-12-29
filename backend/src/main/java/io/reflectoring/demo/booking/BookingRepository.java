package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByJobCustomerOrderByCreatedAtDesc(User customer);

    List<Booking> findByJob(Job job);

    List<Booking> findByProviderOrderByCreatedAtDesc(ProviderProfile provider);

    boolean existsByJobAndProviderAndStatusIn(Job job, ProviderProfile provider,
                                              Collection<BookingStatus> statuses);

    boolean existsByJobAndProvider(Job job, ProviderProfile provider);

    boolean existsByJobAndProviderAndStatus(Job job, ProviderProfile provider, BookingStatus status);

    /* True when any booking on this job is in one of the given statuses. */
    boolean existsByJobAndStatusIn(Job job, Collection<BookingStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);
}
