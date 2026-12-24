package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.Trade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface VerificationDocumentRepository extends JpaRepository<VerificationDocument, Long> {

    List<VerificationDocument> findByProviderOrderByUploadedAtDescIdDesc(ProviderProfile provider);

    List<VerificationDocument> findByProviderAndStatusOrderByUploadedAtDescIdDesc(
            ProviderProfile provider, VerificationDocStatus status);

    List<VerificationDocument> findByProviderAndTradeOrderByUploadedAtDescIdDesc(
            ProviderProfile provider, Trade trade);

    long countByProviderAndStatus(ProviderProfile provider, VerificationDocStatus status);

    long countByProviderAndTradeAndStatus(ProviderProfile provider, Trade trade, VerificationDocStatus status);

    /*
     * Cross-account duplicate detection: a file hash reused on another
     * provider's account is a fraud signal, whatever its row status is.
     */
    @Query("""
            select case when count(d) > 0 then true else false end
            from VerificationDocument d
            where d.sha256Hash = :hash
              and d.provider.id <> :providerId
            """)
    boolean existsHashOnAnotherProvider(@Param("hash") String hash,
                                        @Param("providerId") Long providerId);
}
