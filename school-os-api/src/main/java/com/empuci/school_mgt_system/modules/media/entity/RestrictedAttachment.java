package com.empuci.school_mgt_system.modules.media.entity;

import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadata for sensitive domain attachments stored separately from {@code assets}
 * so general {@code ASSET_VIEW} endpoints cannot discover or download them (ADR-05).
 */
@Entity
@Table(name = "restricted_attachments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RestrictedAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", updatable = false)
    private UUID branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "domain", nullable = false, length = 40, updatable = false)
    private RestrictedAttachmentDomain domain;

    @Column(name = "owner_entity_type", nullable = false, length = 80, updatable = false)
    private String ownerEntityType;

    @Column(name = "owner_entity_id", nullable = false, updatable = false)
    private UUID ownerEntityId;

    @Column(name = "storage_key", nullable = false, length = 255, updatable = false)
    private String storageKey;

    @Column(name = "original_filename", nullable = false, length = 255, updatable = false)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 100, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "sha256", nullable = false, length = 64, updatable = false)
    private String sha256;

    @Column(name = "required_permission", nullable = false, length = 100, updatable = false)
    private String requiredPermission;

    @Column(name = "uploaded_by", nullable = false, updatable = false)
    private UUID uploadedBy;

    @Column(name = "retention_until")
    private Instant retentionUntil;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
