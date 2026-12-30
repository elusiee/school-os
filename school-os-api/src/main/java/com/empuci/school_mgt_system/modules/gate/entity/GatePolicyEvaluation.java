package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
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
@Table(name = "gate_policy_evaluations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class GatePolicyEvaluation implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @JsonIgnore
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    @JsonIgnore
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_profile_id", nullable = false)
    @JsonIgnore
    private StudentProfile studentProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    @JsonIgnore
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 24)
    private GatePolicyEvaluationOutcome outcome;

    @Column(name = "pickup_required", nullable = false)
    private boolean pickupRequired;

    @Column(name = "restriction_matched", nullable = false)
    private boolean restrictionMatched;

    @Column(name = "fail_closed", nullable = false)
    private boolean failClosed;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "matched_rule_ids", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<UUID> matchedRuleIds = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "policy_snapshot", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> policySnapshot = new LinkedHashMap<>();

    @Column(name = "explanation", columnDefinition = "TEXT")
    private String explanation;

    @CreationTimestamp
    @Column(name = "evaluated_at", nullable = false, updatable = false)
    private Instant evaluatedAt;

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
