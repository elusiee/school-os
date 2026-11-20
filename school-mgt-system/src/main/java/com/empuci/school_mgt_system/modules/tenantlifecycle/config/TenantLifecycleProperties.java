package com.empuci.school_mgt_system.modules.tenantlifecycle.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Guard rails for the destructive tenant lifecycle operations.
 *
 * <p>Every value has a conservative default so a fresh installation still behaves safely, but the
 * deployed values should be chosen deliberately. The grace period is what gives a school owner
 * time to change their mind; the retention period is how long the platform keeps the restorable
 * archive after the data itself is gone.</p>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.deletion")
public class TenantLifecycleProperties {

    /** Days a school keeps working after deletion is requested. Minimum 1. */
    private int graceDays = 30;

    /** Days the platform keeps a restorable archive after a purge. */
    private int archiveRetentionDays = 90;

    /** Days a deleted school's slug stays reserved so nobody can re-register it. */
    private int slugReservationDays = 180;

    /** How long an owner must wait before requesting another archive. */
    private int ownerExportCooldownMinutes = 60;

    /** Private directory for export archives. Must be outside any web root. */
    private String archiveDirectory = "data/tenant-archives";

    /** Hard cap for one archive; protects the disk from a runaway export. */
    private long maxArchiveBytes = 2L * 1024 * 1024 * 1024;

    /** Base64-encoded 32-byte AES key. When blank, archives are written unencrypted (dev only). */
    private String archiveKey = "";

    /** Set to false to switch the sweep off entirely (for example during a manual intervention). */
    private boolean schedulerEnabled = true;

    /** Delay between deletion/expiry sweeps. */
    private long sweepDelayMs = 900_000L;

    /** Wait before the first sweep after startup. */
    private long sweepInitialDelayMs = 120_000L;

    /** Rows fetched per JDBC batch while exporting. */
    private int exportFetchSize = 500;
}
