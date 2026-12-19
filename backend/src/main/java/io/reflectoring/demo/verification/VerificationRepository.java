package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.ProviderProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VerificationRepository extends JpaRepository<VerificationRequest, Long> {

    Optional<VerificationRequest> findFirstByProviderOrderBySubmittedAtDesc(ProviderProfile provider);

    List<VerificationRequest> findByStatusOrderBySubmittedAtAsc(VerificationStatus status);

    boolean existsByProviderAndStatus(ProviderProfile provider, VerificationStatus status);
}
