package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.provider.ProviderProfile;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "job_id")
    private Job job;

    @ManyToOne(optional = false)
    @JoinColumn(name = "provider_id")
    private ProviderProfile provider;

    @Column(length = 500)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status = BookingStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(precision = 12, scale = 2)
    private BigDecimal callOutFee;

    @Column(precision = 12, scale = 2)
    private BigDecimal labor;

    @Column(precision = 12, scale = 2)
    private BigDecimal parts;

    @Column(precision = 12, scale = 2)
    private BigDecimal agreedPrice;

    @Column(length = 200)
    private String agreedPriceNote;

    /* Customer's two-way decision on agreedPrice; null until a price is set (or legacy rows). */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AgreedPriceStatus agreedPriceStatus;

    @Column(length = 300)
    private String priceDeclineReason;

    private Instant priceRespondedAt;

    @Column(length = 120)
    private String eta;

    private Instant etaUpdatedAt;

    @Column(length = 500)
    private String cancellationReason;

    private Instant cancelledAt;

    /* Batch E9: who cancelled (CUSTOMER / PROVIDER) so receipts and history stay accurate. */
    @Column(length = 20)
    private String cancelledBy;

    /* Batch E9: requested reschedule window (ISO date/time), pending confirmation. */
    private Instant rescheduleRequestedFor;

    @Column(length = 500)
    private String rescheduleNote;

    private Instant rescheduleRequestedAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RescheduleStatus rescheduleStatus;

    private Instant rescheduleRespondedAt;

    @Column(length = 1000)
    private String disputeReason;

    private Instant disputedAt;

    @Column(length = 500)
    private String completionPin;

    /* Optional agreed scope, stored newline-separated (see QuoteScope). */
    @Column(columnDefinition = "text")
    private String includedItems;

    @Column(columnDefinition = "text")
    private String excludedItems;

    private Integer estimatedDurationMinutes;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "booking_completion_photos", joinColumns = @JoinColumn(name = "booking_id"))
    @Column(name = "filename", nullable = false)
    private java.util.List<String> completionPhotos = new java.util.ArrayList<>();

    public Long getId() { return id; }
    public Job getJob() { return job; }
    public void setJob(Job job) { this.job = job; }
    public ProviderProfile getProvider() { return provider; }
    public void setProvider(ProviderProfile provider) { this.provider = provider; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public BigDecimal getCallOutFee() { return callOutFee; }
    public void setCallOutFee(BigDecimal callOutFee) { this.callOutFee = callOutFee; }
    public BigDecimal getLabor() { return labor; }
    public void setLabor(BigDecimal labor) { this.labor = labor; }
    public BigDecimal getParts() { return parts; }
    public void setParts(BigDecimal parts) { this.parts = parts; }
    public BigDecimal getAgreedPrice() { return agreedPrice; }
    public void setAgreedPrice(BigDecimal agreedPrice) { this.agreedPrice = agreedPrice; }
    public String getAgreedPriceNote() { return agreedPriceNote; }
    public void setAgreedPriceNote(String agreedPriceNote) { this.agreedPriceNote = agreedPriceNote; }
    public AgreedPriceStatus getAgreedPriceStatus() { return agreedPriceStatus; }
    public void setAgreedPriceStatus(AgreedPriceStatus agreedPriceStatus) { this.agreedPriceStatus = agreedPriceStatus; }
    public String getPriceDeclineReason() { return priceDeclineReason; }
    public void setPriceDeclineReason(String priceDeclineReason) { this.priceDeclineReason = priceDeclineReason; }
    public Instant getPriceRespondedAt() { return priceRespondedAt; }
    public void setPriceRespondedAt(Instant priceRespondedAt) { this.priceRespondedAt = priceRespondedAt; }
    public String getEta() { return eta; }
    public void setEta(String eta) { this.eta = eta; }
    public Instant getEtaUpdatedAt() { return etaUpdatedAt; }
    public void setEtaUpdatedAt(Instant etaUpdatedAt) { this.etaUpdatedAt = etaUpdatedAt; }
    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }
    public Instant getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(Instant cancelledAt) { this.cancelledAt = cancelledAt; }
    public String getCancelledBy() { return cancelledBy; }
    public void setCancelledBy(String cancelledBy) { this.cancelledBy = cancelledBy; }
    public Instant getRescheduleRequestedFor() { return rescheduleRequestedFor; }
    public void setRescheduleRequestedFor(Instant rescheduleRequestedFor) { this.rescheduleRequestedFor = rescheduleRequestedFor; }
    public String getRescheduleNote() { return rescheduleNote; }
    public void setRescheduleNote(String rescheduleNote) { this.rescheduleNote = rescheduleNote; }
    public Instant getRescheduleRequestedAt() { return rescheduleRequestedAt; }
    public void setRescheduleRequestedAt(Instant rescheduleRequestedAt) { this.rescheduleRequestedAt = rescheduleRequestedAt; }
    public RescheduleStatus getRescheduleStatus() { return rescheduleStatus; }
    public void setRescheduleStatus(RescheduleStatus rescheduleStatus) { this.rescheduleStatus = rescheduleStatus; }
    public Instant getRescheduleRespondedAt() { return rescheduleRespondedAt; }
    public void setRescheduleRespondedAt(Instant rescheduleRespondedAt) { this.rescheduleRespondedAt = rescheduleRespondedAt; }
    public String getDisputeReason() { return disputeReason; }
    public void setDisputeReason(String disputeReason) { this.disputeReason = disputeReason; }
    public Instant getDisputedAt() { return disputedAt; }
    public void setDisputedAt(Instant disputedAt) { this.disputedAt = disputedAt; }
    public String getCompletionPin() { return completionPin; }
    public void setCompletionPin(String completionPin) { this.completionPin = completionPin; }
    public String getIncludedItems() { return includedItems; }
    public void setIncludedItems(String includedItems) { this.includedItems = includedItems; }
    public String getExcludedItems() { return excludedItems; }
    public void setExcludedItems(String excludedItems) { this.excludedItems = excludedItems; }
    public Integer getEstimatedDurationMinutes() { return estimatedDurationMinutes; }
    public void setEstimatedDurationMinutes(Integer estimatedDurationMinutes) {
        this.estimatedDurationMinutes = estimatedDurationMinutes;
    }
    public java.util.List<String> getCompletionPhotos() { return completionPhotos; }
}