package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A deliberate, auditable, organisation-scoped entitlement exception.
 * Overrides never edit the underlying plan definition.
 */
@Entity
@Table(name = "subscription_entitlement_overrides", indexes = {
        @Index(name = "idx_subscription_overrides_org_code", columnList = "organization_id, resource_code")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EntitlementOverride {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "resource_code", nullable = false, length = 80)
    private String resourceCode;

    @Column(nullable = false, length = 80)
    private String value;

    @Column(columnDefinition = "TEXT")
    private String reason;

    @Column(name = "actor_admin_id")
    private UUID actorAdminId;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Builder.Default
    @Column(nullable = false)
    private Boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
