package io.reflectoring.demo.verification;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One pre-check run over a vault document. Advisory only: a check can never
 * change provider_trades.verification_status (Batch E7 fills these rows with a
 * real engine).
 */
@Entity
@Table(name = "verification_checks")
public class VerificationCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private VerificationDocument document;

    @Column(name = "engine_name", nullable = false)
    private String engineName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationCheckStatus status;

    @Column(name = "doc_type_detected")
    private String docTypeDetected;

    @Column(name = "matches_requested_trade")
    private Boolean matchesRequestedTrade;

    @Column(name = "extracted_name")
    private String extractedName;

    @Column(name = "registration_number")
    private String registrationNumber;

    @Column(name = "issuer")
    private String issuer;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "is_readable")
    private Boolean isReadable;

    @Column(name = "tampering_red_flags", columnDefinition = "text")
    private String tamperingRedFlags;

    @Column(name = "confidence", precision = 4, scale = 3)
    private BigDecimal confidence;

    @Column(name = "summary_for_admin", columnDefinition = "text")
    private String summaryForAdmin;

    @Column(name = "model_version")
    private String modelVersion;

    @Column(name = "prompt_version")
    private String promptVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public VerificationDocument getDocument() { return document; }
    public void setDocument(VerificationDocument document) { this.document = document; }
    public String getEngineName() { return engineName; }
    public void setEngineName(String engineName) { this.engineName = engineName; }
    public VerificationCheckStatus getStatus() { return status; }
    public void setStatus(VerificationCheckStatus status) { this.status = status; }
    public String getDocTypeDetected() { return docTypeDetected; }
    public void setDocTypeDetected(String docTypeDetected) { this.docTypeDetected = docTypeDetected; }
    public Boolean getMatchesRequestedTrade() { return matchesRequestedTrade; }
    public void setMatchesRequestedTrade(Boolean matchesRequestedTrade) { this.matchesRequestedTrade = matchesRequestedTrade; }
    public String getExtractedName() { return extractedName; }
    public void setExtractedName(String extractedName) { this.extractedName = extractedName; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
    public Boolean getIsReadable() { return isReadable; }
    public void setIsReadable(Boolean readable) { this.isReadable = readable; }
    public String getTamperingRedFlags() { return tamperingRedFlags; }
    public void setTamperingRedFlags(String tamperingRedFlags) { this.tamperingRedFlags = tamperingRedFlags; }
    public BigDecimal getConfidence() { return confidence; }
    public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }
    public String getSummaryForAdmin() { return summaryForAdmin; }
    public void setSummaryForAdmin(String summaryForAdmin) { this.summaryForAdmin = summaryForAdmin; }
    public String getModelVersion() { return modelVersion; }
    public void setModelVersion(String modelVersion) { this.modelVersion = modelVersion; }
    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }
    public Instant getCreatedAt() { return createdAt; }
}
