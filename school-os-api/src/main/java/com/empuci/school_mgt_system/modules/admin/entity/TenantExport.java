package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One downloadable archive of a school's data.
 *
 * <p>Lives in the platform database on purpose: the row, the audit trail and the file must
 * survive the tenant wipe they describe. {@code storagePath} is a file name inside the private
 * archive directory, never an absolute path.</p>
 */
@Entity
@Table(name = "tenant_exports", indexes = {
        @Index(name = "idx_tenant_exports_org_created", columnList = "organization_id, created_at"),
        @Index(name = "idx_tenant_exports_status", columnList = "status"),
        @Index(name = "idx_tenant_exports_expiry", columnList = "expires_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TenantExport {

    public static final String KIND_OWNER = "OWNER";
    public static final String KIND_ADMIN = "ADMIN";
    public static final String KIND_PRE_PURGE = "PRE_PURGE";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_READY = "READY";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "organization_slug", nullable = false, length = 120)
    private String organizationSlug;

    @Column(name = "organization_name", nullable = false, length = 255)
    private String organizationName;

    @Column(nullable = false, length = 20)
    private String kind;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "requested_by_kind", nullable = false, length = 20)
    private String requestedByKind;

    @Column(name = "requested_by_id")
    private UUID requestedById;

    @Column(name = "requested_by_email", length = 255)
    private String requestedByEmail;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "storage_path", length = 500)
    private String storagePath;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Column(length = 64)
    private String sha256;

    @Builder.Default
    @Column(nullable = false)
    private Boolean encrypted = false;

    @Builder.Default
    @Column(name = "format_version", nullable = false)
    private Integer formatVersion = 1;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "table_counts", columnDefinition = "jsonb")
    private Map<String, Object> tableCounts;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "downloaded_at")
    private Instant downloadedAt;

    @Builder.Default
    @Column(name = "download_count", nullable = false)
    private Integer downloadCount = 0;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (encrypted == null) encrypted = false;
        if (formatVersion == null) formatVersion = 1;
        if (downloadCount == null) downloadCount = 0;
    }

    public boolean isReady() {
        return STATUS_READY.equals(status);
    }

    /** Convenience for the nullable wrapper column, so callers never unbox a null. */
    public boolean isEncrypted() {
        return Boolean.TRUE.equals(encrypted);
    }

    public boolean isExpired() {
        return expiresAt != null && expiresAt.isBefore(Instant.now());
    }
}
