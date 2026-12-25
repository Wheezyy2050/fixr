package io.reflectoring.demo.notification;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByUserOrderByCreatedAtDesc(User user);
    List<Notification> findByUserAndReadFalse(User user);
    List<Notification> findByUserAndJob(User user, Job job);
    long countByUserAndReadFalse(User user);

    /* Bulk delete scoped to one user; runs in the caller's transaction (service). */
    @Modifying
    @Transactional
    @Query("delete from Notification n where n.user = :user")
    long deleteByUser(User user);
}
