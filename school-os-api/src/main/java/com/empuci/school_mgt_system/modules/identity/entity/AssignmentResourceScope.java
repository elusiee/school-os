package com.empuci.school_mgt_system.modules.identity.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "assignment_resource_scopes",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_assignment_resource_scope",
                        columnNames = {
                                "assignment_id",
                                "resource_type",
                                "resource_id"
                        }
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignmentResourceScope {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false)
    private UserRoleAssignment assignment;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 50)
    private ResourceType resourceType;

    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** MANUAL = granted by a school admin; DERIVED = created from a teaching assignment. */
    @Column(name = "source", nullable = false, length = 20)
    @Builder.Default
    private String source = "MANUAL";
}
