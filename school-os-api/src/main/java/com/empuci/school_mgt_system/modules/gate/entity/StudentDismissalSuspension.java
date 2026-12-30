package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "student_dismissal_suspensions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class StudentDismissalSuspension {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "authorization_id", nullable = false)
    @JsonIgnore
    private StudentDismissalAuthorization authorization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "suspended_by")
    @JsonIgnore
    private User suspendedBy;

    @Column(name = "suspension_reason", nullable = false, columnDefinition = "TEXT")
    private String suspensionReason;

    @CreationTimestamp
    @Column(name = "suspended_at", nullable = false, updatable = false)
    private Instant suspendedAt;

    @Column(name = "suspended_through")
    private LocalDate suspendedThrough;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    @Builder.Default
    private Status status = Status.SUSPENDED;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reinstated_by")
    @JsonIgnore
    private User reinstatedBy;

    @Column(name = "reinstated_at")
    private Instant reinstatedAt;

    @Column(name = "reinstatement_reason", columnDefinition = "TEXT")
    private String reinstatementReason;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public enum Status {
        SUSPENDED,
        REINSTATED,
        EXPIRED
    }
}
