package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, Long> {

    Optional<ProviderProfile> findByUser(User user);

    Page<ProviderProfile> findByAreaContainingIgnoreCase(String area, Pageable pageable);

    /*
     * Trade filters go through provider_trades, so a provider who works in
     * several trades is found under each of them exactly once.
     */
    @Query(value = """
            select distinct p from ProviderProfile p join p.providerTrades t
            where t.id.trade = :trade
              and lower(p.area) like lower(concat('%', :area, '%'))
            """,
            countQuery = """
            select count(distinct p.id) from ProviderProfile p join p.providerTrades t
            where t.id.trade = :trade
              and lower(p.area) like lower(concat('%', :area, '%'))
            """)
    Page<ProviderProfile> findByTradeAndAreaContainingIgnoreCase(@Param("trade") Trade trade,
                                                                 @Param("area") String area,
                                                                 Pageable pageable);

    @Query("""
            select distinct p from ProviderProfile p join p.providerTrades t
            where t.id.trade = :trade
            """)
    List<ProviderProfile> findByTrade(@Param("trade") Trade trade);
}
