package io.reflectoring.demo.provider;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.io.Serializable;
import java.util.Objects;

/**
 * Composite key of provider_trades: (provider_id, trade), matching the V3
 * primary key. providerId is derived from the owning ProviderProfile through
 * {@code @MapsId}.
 */
@Embeddable
public class ProviderTradeId implements Serializable {

    @Column(name = "provider_id", nullable = false)
    private Long providerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "trade", nullable = false)
    private Trade trade;

    protected ProviderTradeId() {
    }

    public ProviderTradeId(Long providerId, Trade trade) {
        this.providerId = providerId;
        this.trade = trade;
    }

    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public Trade getTrade() { return trade; }
    public void setTrade(Trade trade) { this.trade = trade; }

    @Override
    public boolean equals(Object other) {
        return other instanceof ProviderTradeId that
                && Objects.equals(providerId, that.providerId)
                && trade == that.trade;
    }

    @Override
    public int hashCode() {
        return Objects.hash(providerId, trade);
    }
}
