package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_device_events")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentDeviceEvent {

    @Id
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "computer_id", nullable = false)
    private AssessmentComputer computer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lease_id")
    private AssessmentDeviceLease lease;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private User actor;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(columnDefinition = "text")
    private String reason;

    @CreationTimestamp
    @Column(name = "occurred_at", updatable = false, nullable = false)
    private OffsetDateTime occurredAt;
}
