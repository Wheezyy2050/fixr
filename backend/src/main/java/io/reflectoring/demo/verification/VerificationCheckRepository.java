package io.reflectoring.demo.verification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VerificationCheckRepository extends JpaRepository<VerificationCheck, Long> {

    Optional<VerificationCheck> findFirstByDocumentOrderByCreatedAtDescIdDesc(VerificationDocument document);
}
