package io.reflectoring.demo.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Configuration for the Batch E8 automated vault retention policy. All values
 * are overridable via environment variables or application.properties, e.g.
 * `fixr.retention.pending-days=30` or `FIXR_RETENTION_PENDING_DAYS=30`.
 *
 * <p>Defaults are documented safe values for the South African beta. The
 * scheduled job is disabled by default so it never purges during local
 * development or automated tests unless explicitly opted in.</p>
 */
@Component
@ConfigurationProperties(prefix = "fixr.retention")
public class RetentionProperties {

    private boolean enabled = false;
    private boolean dryRun = true;
    private String cron = "0 0 2 * * *";
    private int pendingDays = 30;
    private int verifiedDays = 90;
    private String vaultDir = "verification-uploads";
    private String privateUploadsDir = "private-uploads";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public void setDryRun(boolean dryRun) {
        this.dryRun = dryRun;
    }

    public String getCron() {
        return cron;
    }

    public void setCron(String cron) {
        this.cron = cron;
    }

    public int getPendingDays() {
        return pendingDays;
    }

    public void setPendingDays(int pendingDays) {
        this.pendingDays = pendingDays;
    }

    public int getVerifiedDays() {
        return verifiedDays;
    }

    public void setVerifiedDays(int verifiedDays) {
        this.verifiedDays = verifiedDays;
    }

    public String getVaultDir() {
        return vaultDir;
    }

    public void setVaultDir(String vaultDir) {
        this.vaultDir = vaultDir;
    }

    public String getPrivateUploadsDir() {
        return privateUploadsDir;
    }

    public void setPrivateUploadsDir(String privateUploadsDir) {
        this.privateUploadsDir = privateUploadsDir;
    }

    /** Effective scheduling delay as a Duration (for tests that want to run the job eagerly). */
    public Duration cronAsDelay() {
        return Duration.ofHours(24);
    }
}
