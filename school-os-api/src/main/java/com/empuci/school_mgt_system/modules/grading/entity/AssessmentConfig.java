package com.empuci.school_mgt_system.modules.grading.entity;

import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.empuci.school_mgt_system.security.TenantScoped;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "assessment_configs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class AssessmentConfig implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "weight_percentage", nullable = false)
    private BigDecimal weightPercentage;

    @Column(name = "max_score", nullable = false)
    private BigDecimal maxScore;

    @Column(nullable = false)
    private Integer sequence;

    @Column(name = "is_locked")
    @Builder.Default
    private Boolean isLocked = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_mode", nullable = false, length = 20)
    @Builder.Default
    private AssessmentDeliveryMode deliveryMode = AssessmentDeliveryMode.PAPER;

    @Enumerated(EnumType.STRING)
    @Column(name = "aggregation_policy", nullable = false, length = 20)
    @Builder.Default
    private AssessmentAggregationPolicy aggregationPolicy = AssessmentAggregationPolicy.SINGLE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "term_id", nullable = false)
    private Term term;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_id")
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id")
    private Classes classes;

    // Add relationships for branch, organization, and academic session if needed
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "academic_session_id", nullable = false)
    private AcademicSession academicSession;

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
