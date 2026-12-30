package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionSource;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionStatus;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
        name = "student_dismissal_decisions",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_student_dismissal_decision_source",
                columnNames = {"authorization_id", "decision_source"}
        )
)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class StudentDismissalDecision {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "authorization_id", nullable = false)
    @JsonIgnore
    private StudentDismissalAuthorization authorization;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision_source", nullable = false, length = 12)
    private StudentDismissalDecisionSource decisionSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision_status", nullable = false, length = 12)
    private StudentDismissalDecisionStatus decisionStatus;

    @Column(name = "effective_start_date")
    private LocalDate effectiveStartDate;

    @Column(name = "effective_end_date")
    private LocalDate effectiveEndDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    @JsonIgnore
    private User decidedBy;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @UpdateTimestamp
    @Column(name = "decided_at", nullable = false)
    private Instant decidedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
