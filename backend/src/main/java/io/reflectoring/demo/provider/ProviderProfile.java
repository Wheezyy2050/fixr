package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.User;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Entity
@Table(name = "provider_profiles")
public class ProviderProfile {

    public static final int DEFAULT_RADIUS_KM = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Trade trade;

    /*
     * Every trade this provider works in. The legacy `trade` column above stays
     * the primary trade; provider_trades is the full set and each row carries
     * that trade's verification state.
     */
    @OneToMany(mappedBy = "provider", cascade = CascadeType.ALL,
            orphanRemoval = true, fetch = FetchType.EAGER)
    private List<ProviderTrade> providerTrades = new ArrayList<>();

    @Column(nullable = false)
    private String area;

    @Column(length = 1000)
    private String bio;

    private Integer yearsExperience;

    @Column(nullable = false)
    private boolean verified = false;

    /* Coarse base point (about 1 km). Null until the provider shares it. */
    private Double latitude;
    private Double longitude;

    /* Null means the default radius. */
    private Integer serviceRadiusKm;

    /* Null means yes: customers see the distance. */
    private Boolean shareDistance;

    /* WhatsApp number, international digits only (e.g. 27821234567). Nullable. */
    private String whatsappNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AvailabilityStatus availability = AvailabilityStatus.ONLINE;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "provider_portfolio_photos", joinColumns = @JoinColumn(name = "provider_id"))
    @Column(name = "filename", nullable = false)
    private List<String> portfolioPhotos = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "provider_quote_templates", joinColumns = @JoinColumn(name = "provider_id"))
    private List<QuoteTemplate> quoteTemplates = new ArrayList<>();

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Trade getTrade() { return trade; }
    public void setTrade(Trade trade) { this.trade = trade; }

    /* All trades, primary first, then enum order. Falls back to the legacy column. */
    public List<Trade> getTrades() {
        if (providerTrades.isEmpty()) {
            return trade == null ? List.of() : List.of(trade);
        }
        return providerTrades.stream()
                .sorted(Comparator.comparing(ProviderTrade::isPrimary).reversed()
                        .thenComparing(entry -> entry.getTrade().ordinal()))
                .map(ProviderTrade::getTrade)
                .distinct()
                .toList();
    }

    public Trade getPrimaryTrade() {
        return providerTrades.stream()
                .filter(ProviderTrade::isPrimary)
                .map(ProviderTrade::getTrade)
                .findFirst()
                .orElse(trade);
    }

    /* Trade matching always tests the full set, never just the legacy column. */
    public boolean offers(Trade candidate) {
        if (candidate == null) return false;
        if (providerTrades.isEmpty()) return trade == candidate;
        return providerTrades.stream().anyMatch(entry -> entry.getTrade() == candidate);
    }

    /*
     * Reconciles the full set and keeps the legacy trade column on the primary.
     * Existing rows are kept (and only their primary flag changes), so adding a
     * new trade never resets another trade's verification; a brand-new row
     * starts UNVERIFIED.
     */
    public void setTrades(List<Trade> values, Trade primary) {
        Set<Trade> unique = new LinkedHashSet<>();
        if (values != null) {
            values.stream().filter(Objects::nonNull).forEach(unique::add);
        }
        if (unique.isEmpty()) {
            throw new IllegalArgumentException("At least one trade is required");
        }
        Trade chosen = primary != null && unique.contains(primary)
                ? primary
                : unique.iterator().next();

        providerTrades.removeIf(row -> !unique.contains(row.getTrade()));
        for (Trade value : unique) {
            ProviderTrade row = tradeRow(value).orElseGet(() -> {
                ProviderTrade created = new ProviderTrade(this, value);
                providerTrades.add(created);
                return created;
            });
            row.setPrimary(value == chosen);
        }
        this.trade = chosen;
    }

    /** The provider_trades row for one trade, if the provider works in it. */
    public Optional<ProviderTrade> tradeRow(Trade value) {
        return providerTrades.stream().filter(row -> row.getTrade() == value).findFirst();
    }

    /** Every trade row, with its verification state. */
    public List<ProviderTrade> getProviderTradeRows() {
        return providerTrades;
    }

    /** True only when an admin verified this specific trade and it is not expired. */
    public boolean isTradeVerified(Trade value) {
        return tradeRow(value).map(ProviderTrade::isCurrentlyVerified).orElse(false);
    }

    public boolean hasExpiredTradeVerification(Trade value) {
        return tradeRow(value)
                .map(row -> row.isExpired()
                        && row.getVerificationStatus() == io.reflectoring.demo.verification.TradeVerificationStatus.VERIFIED)
                .orElse(false);
    }

    /** High-risk trades need a current VERIFIED credential before work. */
    public boolean needsTradeVerification(Trade value) {
        return TradeRisk.requiresVerifiedCredential(value) && !isTradeVerified(value);
    }

    /* Keeps the legacy account flag meaningful: at least one trade is verified. */
    public void syncLegacyVerifiedFlag() {
        this.verified = providerTrades.stream().anyMatch(ProviderTrade::isCurrentlyVerified);
    }
    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public Integer getYearsExperience() { return yearsExperience; }
    public void setYearsExperience(Integer yearsExperience) { this.yearsExperience = yearsExperience; }
    public boolean isVerified() { return verified; }
    public void setVerified(boolean verified) { this.verified = verified; }

    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public boolean hasLocation() { return latitude != null && longitude != null; }
    public void setLocation(Double latitude, Double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }
    public void clearLocation() {
        this.latitude = null;
        this.longitude = null;
    }

    public int getServiceRadiusKm() { return serviceRadiusKm == null ? DEFAULT_RADIUS_KM : serviceRadiusKm; }
    public void setServiceRadiusKm(Integer serviceRadiusKm) { this.serviceRadiusKm = serviceRadiusKm; }

    public boolean isShareDistance() { return shareDistance == null || shareDistance; }
    public void setShareDistance(Boolean shareDistance) { this.shareDistance = shareDistance; }

    public String getWhatsappNumber() { return whatsappNumber; }
    public void setWhatsappNumber(String whatsappNumber) { this.whatsappNumber = whatsappNumber; }

    public AvailabilityStatus getAvailability() { return availability; }
    public void setAvailability(AvailabilityStatus availability) { this.availability = availability; }
    public List<String> getPortfolioPhotos() { return portfolioPhotos; }
    public List<QuoteTemplate> getQuoteTemplates() { return quoteTemplates; }
}
