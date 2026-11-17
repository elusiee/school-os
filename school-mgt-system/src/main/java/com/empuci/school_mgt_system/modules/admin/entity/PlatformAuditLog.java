package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;

@Entity
@Table(name = "platform_audit_logs", indexes = {
        @Index(name = "idx_platform_audit_admin", columnList = "admin_id"),
        @Index(name = "idx_platform_audit_organization", columnList = "organization_id"),
        @Index(name = "idx_platform_audit_target_user", columnList = "target_user_id"),
        @Index(name = "idx_platform_audit_action", columnList = "action"),
        @Index(name = "idx_platform_audit_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id")
    private PlatformAdmin admin;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "target_user_id")
    private UUID targetUserId;

    @Column(nullable = false, length = 150)
    private String action;

    @Column(name = "resource_type", length = 100)
    private String resourceType;

    @Column(name = "resource_id")
    private UUID resourceId;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "ip_address", length = 45) // String representation matching INET type capabilities
    private String ipAddress;

    @Column(name = "user_agent", columnDefinition = "TEXT")
    private String userAgent;

    @Builder.Default
    @Column(nullable = false)
    private Boolean success = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
