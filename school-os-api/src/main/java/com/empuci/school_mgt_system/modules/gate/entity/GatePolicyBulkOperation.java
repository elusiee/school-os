package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyBulkOperationStatus;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.empuci.school_mgt_system.security.TenantScoped;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "gate_policy_bulk_operations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class GatePolicyBulkOperation implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @JsonIgnore
    private Organization organization;

    @Column(name = "operation_id", nullable = false)
    private UUID operationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_user_id", nullable = false)
    @JsonIgnore
    private User parentUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private GatePolicyBulkOperationStatus status;

    @Column(name = "payload_fingerprint", nullable = false, length = 64)
    private String payloadFingerprint;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "student_ids", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<UUID> studentIds = new ArrayList<>();

    @Column(name = "failed_student_id")
    private UUID failedStudentId;

    @Column(name = "failure_validation", columnDefinition = "TEXT")
    private String failureValidation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_rule_ids", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<UUID> resultRuleIds = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "outcome_details", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> outcomeDetails = new LinkedHashMap<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Override
    public UUID getOrganizationId() {
        return organization == null ? null : organization.getId();
    }

    @Override
    public void setOrganizationId(UUID organizationId) {
        if (organization != null && organization.getId().equals(organizationId)) {
            return;
        }
        if (organizationId == null) {
            organization = null;
        } else {
            Organization reference = new Organization();
            reference.setId(organizationId);
            organization = reference;
        }
    }
}
