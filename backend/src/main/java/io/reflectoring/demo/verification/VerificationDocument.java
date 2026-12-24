package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.Trade;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Metadata for one file in the private credential vault. The bytes live on
 * disk under an opaque UUID storage key; original filenames and hashes are
 * kept for the audit trail, never the filesystem path.
 */
@Entity
@Table(name = "verification_documents")
public class VerificationDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    private ProviderProfile provider;

    /* Null for account-wide documents (GOV_ID, PROOF_OF_ADDRESS). */
    @Enumerated(EnumType.STRING)
    @Column(name = "trade")
    private Trade trade;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false)
    private VerificationDocType docType;

    /* UUID-based name on disk. Never the original filename or a path. */
    @Column(name = "storage_key", nullable = false, unique = true)
    private String storageKey;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "sha256_hash", nullable = false, length = 64)
    private String sha256Hash;

    @Column(name = "submitted_reg_number")
    private String submittedRegNumber;

    @Column(name = "submitted_expires_at")
    private LocalDate submittedExpiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationDocStatus status = VerificationDocStatus.ACTIVE;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt = Instant.now();

    @Column(name = "purged_at")
    private Instant purgedAt;

    public Long getId() { return id; }
    public ProviderProfile getProvider() { return provider; }
    public void setProvider(ProviderProfile provider) { this.provider = provider; }
    public Trade getTrade() { return trade; }
    public void setTrade(Trade trade) { this.trade = trade; }
    public VerificationDocType getDocType() { return docType; }
    public void setDocType(VerificationDocType docType) { this.docType = docType; }
    public String getStorageKey() { return storageKey; }
    public void setStorageKey(String storageKey) { this.storageKey = storageKey; }
    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getSha256Hash() { return sha256Hash; }
    public void setSha256Hash(String sha256Hash) { this.sha256Hash = sha256Hash; }
    public String getSubmittedRegNumber() { return submittedRegNumber; }
    public void setSubmittedRegNumber(String submittedRegNumber) { this.submittedRegNumber = submittedRegNumber; }
    public LocalDate getSubmittedExpiresAt() { return submittedExpiresAt; }
    public void setSubmittedExpiresAt(LocalDate submittedExpiresAt) { this.submittedExpiresAt = submittedExpiresAt; }
    public VerificationDocStatus getStatus() { return status; }
    public void setStatus(VerificationDocStatus status) { this.status = status; }
    public Instant getUploadedAt() { return uploadedAt; }
    public Instant getPurgedAt() { return purgedAt; }
    public void setPurgedAt(Instant purgedAt) { this.purgedAt = purgedAt; }
}
