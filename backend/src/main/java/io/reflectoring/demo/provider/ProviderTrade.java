package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.verification.TradeVerificationStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * One trade a provider works in, keyed by (provider_id, trade). The row also
 * carries that trade's credential state: the legacy {@code trade} column on
 * provider_profiles stays synced to the primary row.
 */
@Entity
@Table(name = "provider_trades")
public class ProviderTrade {

    @EmbeddedId
    private ProviderTradeId id = new ProviderTradeId();

    @MapsId("providerId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private ProviderProfile provider;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false)
    private TradeVerificationStatus verificationStatus = TradeVerificationStatus.UNVERIFIED;

    @Column(name = "reg_number_normalized")
    private String regNumberNormalized;

    @Column(name = "license_expires_at")
    private LocalDate licenseExpiresAt;

    @Column(name = "review_note", columnDefinition = "text")
    private String reviewNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by")
    private User verifiedBy;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    protected ProviderTrade() {
    }

    /** Convenience constructor for pure trade-set logic (kept for the E3 tests). */
    public ProviderTrade(Trade trade, boolean primary) {
        this.id = new ProviderTradeId(null, trade);
        this.primary = primary;
    }

    public ProviderTrade(ProviderProfile provider, Trade trade) {
        this.id = new ProviderTradeId(provider.getId(), trade);
        this.provider = provider;
    }

    public ProviderTradeId getId() { return id; }
    public ProviderProfile getProvider() { return provider; }
    public void setProvider(ProviderProfile provider) {
        this.provider = provider;
        if (provider != null && id != null) {
            id.setProviderId(provider.getId());
        }
    }
    public Trade getTrade() { return id.getTrade(); }
    public boolean isPrimary() { return primary; }
    public void setPrimary(boolean primary) { this.primary = primary; }

    public TradeVerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(TradeVerificationStatus verificationStatus) {
        this.verificationStatus = verificationStatus;
    }
    public String getRegNumberNormalized() { return regNumberNormalized; }
    public void setRegNumberNormalized(String regNumberNormalized) {
        this.regNumberNormalized = regNumberNormalized;
    }
    public LocalDate getLicenseExpiresAt() { return licenseExpiresAt; }
    public void setLicenseExpiresAt(LocalDate licenseExpiresAt) { this.licenseExpiresAt = licenseExpiresAt; }
    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String reviewNote) { this.reviewNote = reviewNote; }
    public User getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(User verifiedBy) { this.verifiedBy = verifiedBy; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }

    public boolean isExpired() {
        return licenseExpiresAt != null && licenseExpiresAt.isBefore(LocalDate.now());
    }

    /**
     * Verified means an admin approved this trade and any licence date has not
     * passed. An expired credential never counts as verified.
     */
    public boolean isCurrentlyVerified() {
        return verificationStatus == TradeVerificationStatus.VERIFIED && !isExpired();
    }

    /* Identity is the (provider, trade) key, so flags never change the hash. */
    @Override
    public boolean equals(Object other) {
        return other instanceof ProviderTrade that && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
