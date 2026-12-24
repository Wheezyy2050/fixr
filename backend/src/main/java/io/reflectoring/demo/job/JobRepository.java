package io.reflectoring.demo.job;

import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface JobRepository extends JpaRepository<Job, Long> {
    List<Job> findByCustomerOrderByCreatedAtDesc(User customer);

    List<Job> findByStatusOrderByCreatedAtDesc(JobStatus status);

    List<Job> findByStatusAndTradeOrderByCreatedAtDesc(JobStatus status, Trade trade);

    List<Job> findByStatusAndTradeInOrderByCreatedAtDesc(JobStatus status, Collection<Trade> trades);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Job j where j.id = :id")
    Optional<Job> findByIdForUpdate(@Param("id") Long id);
}
