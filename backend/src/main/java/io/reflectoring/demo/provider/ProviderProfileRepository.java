package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, Long> {

    Optional<ProviderProfile> findByUser(User user);

    Page<ProviderProfile> findByAreaContainingIgnoreCase(String area, Pageable pageable);

    Page<ProviderProfile> findByTradeAndAreaContainingIgnoreCase(Trade trade, String area, Pageable pageable);
}