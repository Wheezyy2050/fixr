package io.reflectoring.demo.dispute;

import io.reflectoring.demo.booking.Booking;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DisputeRepository extends JpaRepository<Dispute, Long> {

    Optional<Dispute> findByBookingId(Long bookingId);

    List<Dispute> findByOpenedByOrResolvedBy(User openedBy, User resolvedBy);

    List<Dispute> findByBookingIdOrderByCreatedAtDesc(Long bookingId);

    List<Dispute> findByStatusOrderByCreatedAtDesc(DisputeStatus status);

    boolean existsByBookingIdAndStatus(Long bookingId, DisputeStatus status);

    /* Used to grant admins read access to photos/messages on disputed jobs. */
    @Query(
        "select count(d) > 0 from Dispute d " +
        "where d.booking.job = :job and d.status in :statuses"
    )
    boolean existsByBookingJobAndStatusIn(
        @Param("job") Job job,
        @Param("statuses") Collection<DisputeStatus> statuses);
}
