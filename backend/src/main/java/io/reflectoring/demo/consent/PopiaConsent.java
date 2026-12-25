package io.reflectoring.demo.consent;

import io.reflectoring.demo.user.User;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * One POPIA Act 4 of 2013 consent record per (user, consent type, policy
 * version). At most one row may be GRANTED for the same combination, enforced
 * by the partial unique index in V11__popia_consent_and_security_audit.sql.
 *
 * <p>Withdrawal flips {@link #status} to {@code WITHDRAWN} and stamps
 * {@link #withdrawnAt}; the row is kept for the audit trail so a provider's
 * consent history is never silently erased.</p>
 */
@Entity
@Table(name = "popia_consent")
public class PopiaConsent {

    public enum ConsentType {
        VERIFICATION_DOCUMENTS,
        CREDENTIAL_PROCESSING
    }

    public enum ConsentStatus {
        GRANTED,
        WITHDRAWN,
        EXPIRED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "consent_type", nullable = false, length = 100)
    private ConsentType consentType;

    @Column(name = "purpose", nullable = false, length = 500)
    private String purpose;

    @Column(name = "policy_version", nullable = false, length = 50)
    private String policyVersion;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt = Instant.now();

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private ConsentStatus status = ConsentStatus.GRANTED;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public ConsentType getConsentType() { return consentType; }
    public void setConsentType(ConsentType consentType) { this.consentType = consentType; }
    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }
    public String getPolicyVersion() { return policyVersion; }
    public void setPolicyVersion(String policyVersion) { this.policyVersion = policyVersion; }
    public Instant getGrantedAt() { return grantedAt; }
    public void setGrantedAt(Instant grantedAt) { this.grantedAt = grantedAt; }
    public Instant getWithdrawnAt() { return withdrawnAt; }
    public void setWithdrawnAt(Instant withdrawnAt) { this.withdrawnAt = withdrawnAt; }
    public ConsentStatus getStatus() { return status; }
    public void setStatus(ConsentStatus status) { this.status = status; }

    /** Active consent: granted, not yet withdrawn. */
    public boolean isActive() {
        return status == ConsentStatus.GRANTED && withdrawnAt == null;
    }
}
