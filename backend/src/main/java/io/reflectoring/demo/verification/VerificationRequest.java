package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.ProviderProfile;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "verification_requests")
public class VerificationRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "provider_id")
    private ProviderProfile provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationStatus status = VerificationStatus.PENDING;

    @Column(length = 500)
    private String reviewerNote;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "verification_documents_legacy", joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "filename", nullable = false)
    private List<String> documents = new ArrayList<>();

    @Column(nullable = false, updatable = false)
    private Instant submittedAt = Instant.now();

    private Instant reviewedAt;

    public Long getId() { return id; }
    public ProviderProfile getProvider() { return provider; }
    public void setProvider(ProviderProfile provider) { this.provider = provider; }
    public VerificationStatus getStatus() { return status; }
    public void setStatus(VerificationStatus status) { this.status = status; }
    public String getReviewerNote() { return reviewerNote; }
    public void setReviewerNote(String reviewerNote) { this.reviewerNote = reviewerNote; }
    public List<String> getDocuments() { return documents; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
}
