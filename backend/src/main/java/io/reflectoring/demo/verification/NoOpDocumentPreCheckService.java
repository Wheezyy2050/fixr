package io.reflectoring.demo.verification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Default pre-check when no AI/KYC engine is configured
 * ({@code fixr.verification.ai.enabled=false}, the shipped default). It records
 * a SKIPPED check and never marks anything verified.
 *
 * <p>Batch E7 adds a real {@link DocumentPreCheckService} for when the flag is
 * true; this bean is only created while the flag is false.</p>
 */
@Service
@ConditionalOnProperty(name = "fixr.verification.ai.enabled", havingValue = "false", matchIfMissing = true)
public class NoOpDocumentPreCheckService implements DocumentPreCheckService {

    private static final Logger log = LoggerFactory.getLogger(NoOpDocumentPreCheckService.class);

    @Override
    public String engineName() {
        return "NOOP";
    }

    @Override
    public PreCheckResult preCheck(PreCheckRequest request) {
        log.info("Automated document pre-check is disabled; recording a SKIPPED check for manual review.");
        return PreCheckResult.skipped("Automated pre-check disabled - manual review.");
    }
}
