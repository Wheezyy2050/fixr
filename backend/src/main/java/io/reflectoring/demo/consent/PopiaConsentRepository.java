package io.reflectoring.demo.consent;

import io.reflectoring.demo.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PopiaConsentRepository extends JpaRepository<PopiaConsent, Long> {

    List<PopiaConsent> findByUserOrderByGrantedAtDesc(User user);

    Optional<PopiaConsent> findFirstByUserAndConsentTypeAndPolicyVersionOrderByGrantedAtDesc(
            User user, PopiaConsent.ConsentType consentType, String policyVersion);

    boolean existsByUserAndConsentTypeAndPolicyVersionAndStatusAndWithdrawnAtIsNull(
            User user, PopiaConsent.ConsentType consentType, String policyVersion,
            PopiaConsent.ConsentStatus status);
}
