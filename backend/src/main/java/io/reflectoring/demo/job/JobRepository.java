package io.reflectoring.demo.job;

import io.reflectoring.demo.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobRepository extends JpaRepository<Job, Long> {
    List<Job> findByCustomerOrderByCreatedAtDesc(User customer);
}