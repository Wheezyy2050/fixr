package io.reflectoring.demo.consent;

import io.reflectoring.demo.audit.SecurityAuditEvent;
import io.reflectoring.demo.audit.SecurityAuditEventRepository;
import io.reflectoring.demo.audit.SecurityAuditService;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static io.reflectoring.demo.consent.PopiaConsent.ConsentStatus;
import static io.reflectoring.demo.consent.PopiaConsent.ConsentType;

/**
 * POPIA Act 4 of 2013 consent for verification document uploads and credential
 * processing.
 *
 * <p>Consent is explicit per purpose and policy version. A provider must have
 * an active (GRANTED, not withdrawn) consent before verification documents may
 * be uploaded. Withdrawal halts further automated processing but keeps the
 * record for the audit trail.</p>
 */
@Service
@Transactional(readOnly = true)
public class PopiaConsentService {

    /** Current POPIA policy version. Bump this when the notice text changes. */
    private final String policyVersion;

    private final PopiaConsentRepository consents;
    private final UserRepository users;
    private final SecurityAuditService audit;

    public PopiaConsentService(PopiaConsentRepository consents,
                               UserRepository users,
                               SecurityAuditService audit,
                               @Value("${fixr.popia.policy-version:v1.0}") String policyVersion) {
        this.consents = consents;
        this.users = users;
        this.audit = audit;
        this.policyVersion = policyVersion;
    }

    /** Current POPIA policy version (used by the consent UI notice). */
    public String policyVersion() {
        return policyVersion;
    }

    /** Returns true when the user has active consent for the given purpose. */
    public boolean hasActiveConsent(Long userId, ConsentType consentType) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        return consents.existsByUserAndConsentTypeAndPolicyVersionAndStatusAndWithdrawnAtIsNull(
                user, consentType, policyVersion, ConsentStatus.GRANTED);
    }

    /** Current consent status for a purpose, or null when none has been recorded. */
    public ConsentStatus consentStatus(Long userId, ConsentType consentType) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        Optional<PopiaConsent> latest = consents.findFirstByUserAndConsentTypeAndPolicyVersionOrderByGrantedAtDesc(
                user, consentType, policyVersion);
        return latest.map(PopiaConsent::getStatus).orElse(null);
    }

    /** All consent records for a user (most recent first), for the "view consent" screen. */
    public List<PopiaConsent> consentsFor(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        return consents.findByUserOrderByGrantedAtDesc(user);
    }

    /**
     * Grants (or re-grants) consent for a purpose. Any previously active consent
     * for the same (user, purpose, policy version) is withdrawn first so at most
     * one GRANTED row exists per combination.
     */
    @Transactional
    public PopiaConsent grantConsent(Long userId, ConsentType consentType, String purpose) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        List<PopiaConsent> active = consents.findByUserOrderByGrantedAtDesc(user).stream()
                .filter(c -> c.getConsentType() == consentType
                        && policyVersion.equals(c.getPolicyVersion())
                        && c.getStatus() == ConsentStatus.GRANTED)
                .toList();
        for (PopiaConsent existing : active) {
            existing.setStatus(ConsentStatus.WITHDRAWN);
            existing.setWithdrawnAt(Instant.now());
            consents.save(existing);
            audit.record("CONSENT_WITHDRAWN", user.getId(), user.getRole().name(),
                    "popia_consent", existing.getId(),
                    "type=" + consentType + " policy=" + policyVersion + " superseded-by-regrant");
        }

        PopiaConsent consent = new PopiaConsent();
        consent.setUser(user);
        consent.setConsentType(consentType);
        consent.setPurpose(purpose);
        consent.setPolicyVersion(policyVersion);
        consent.setStatus(ConsentStatus.GRANTED);
        consent.setGrantedAt(Instant.now());
        PopiaConsent saved = consents.save(consent);

        audit.record("CONSENT_GRANTED", user.getId(), user.getRole().name(),
                "popia_consent", saved.getId(),
                "type=" + consentType + " policy=" + policyVersion);
        return saved;
    }

    /**
     * Withdraws active consent for a purpose. Halts further automated
     * processing for that purpose. Returns the withdrawn record.
     */
    @Transactional
    public PopiaConsent withdrawConsent(Long userId, ConsentType consentType) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        Optional<PopiaConsent> active = consents.findByUserOrderByGrantedAtDesc(user).stream()
                .filter(c -> c.getConsentType() == consentType
                        && policyVersion.equals(c.getPolicyVersion())
                        && c.getStatus() == ConsentStatus.GRANTED && c.getWithdrawnAt() == null)
                .findFirst();

        if (active.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No active consent to withdraw for " + consentType);
        }

        PopiaConsent consent = active.get();
        consent.setStatus(ConsentStatus.WITHDRAWN);
        consent.setWithdrawnAt(Instant.now());
        consents.save(consent);

        audit.record("CONSENT_WITHDRAWN", user.getId(), user.getRole().name(),
                "popia_consent", consent.getId(),
                "type=" + consentType + " policy=" + policyVersion);
        return consent;
    }

    /** Rejects the request when the user lacks active consent for document uploads. */
    public void requireDocumentUploadConsent(Long userId) {
        if (!hasActiveConsent(userId, ConsentType.VERIFICATION_DOCUMENTS)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You must consent to Fixr processing your verification documents before uploading.");
        }
        if (!hasActiveConsent(userId, ConsentType.CREDENTIAL_PROCESSING)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You must consent to Fixr processing your credentials before uploading documents.");
        }
    }
}
