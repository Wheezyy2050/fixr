package io.reflectoring.demo.provider;

import io.reflectoring.demo.verification.TradeVerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProviderTradeRepository extends JpaRepository<ProviderTrade, ProviderTradeId> {

    long countByVerificationStatus(TradeVerificationStatus status);

    @Query("""
            select t from ProviderTrade t
            join fetch t.provider p
            join fetch p.user
            order by p.user.fullName asc, t.id.trade asc
            """)
    List<ProviderTrade> findAllWithProvider();

    @Query("""
            select t from ProviderTrade t
            join fetch t.provider p
            join fetch p.user
            where t.verificationStatus = :status
            order by p.user.fullName asc, t.id.trade asc
            """)
    List<ProviderTrade> findByStatusWithProvider(@Param("status") TradeVerificationStatus status);

    /*
     * A normalized registration number may only be VERIFIED once per trade
     * across all accounts. The partial unique index is the final guard; this
     * query gives the admin a clean 409 before hitting it.
     */
    @Query("""
            select case when count(t) > 0 then true else false end
            from ProviderTrade t
            where t.id.trade = :trade
              and t.regNumberNormalized = :regNumber
              and t.verificationStatus = :status
              and t.id.providerId <> :providerId
            """)
    boolean existsVerifiedRegistrationForAnotherProvider(
            @Param("trade") Trade trade,
            @Param("regNumber") String regNumber,
            @Param("status") TradeVerificationStatus status,
            @Param("providerId") Long providerId);
}
