package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * A deleted school's identity, kept after the tenant rows are gone.
 *
 * <p>It reserves the slug (so nobody can register a look-alike address and phish former users),
 * points at the archive a restore should use, and preserves what was deleted, when, by whom and
 * why. A restore marks the row rather than removing it, so the full history remains visible.</p>
 */
@Entity
@Table(name = "tenant_tombstones", indexes = {
        @Index(name = "idx_tenant_tombstones_slug", columnList = "slug"),
        @Index(name = "idx_tenant_tombstones_purged", columnList = "purged_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TenantTombstone {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 120)
    private String slug;

    @Column(nullable = false)
    private String name;

    @Column(name = "requested_by_kind", nullable = false, length = 20)
    private String requestedByKind;

    @Column(name = "requested_by_id")
    private UUID requestedById;

    @Column(name = "requested_by_email", length = 255)
    private String requestedByEmail;

    @Column(length = 500)
    private String reason;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "purged_at")
    private Instant purgedAt;

    @Column(name = "archive_export_id")
    private UUID archiveExportId;

    @Column(name = "slug_reserved_until", nullable = false)
    private Instant slugReservedUntil;

    @Column(name = "restored_at")
    private Instant restoredAt;

    @Column(name = "restored_organization_id")
    private UUID restoredOrganizationId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
