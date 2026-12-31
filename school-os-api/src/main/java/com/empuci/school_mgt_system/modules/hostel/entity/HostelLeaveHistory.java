package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_leave_history")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelLeaveHistory {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "leave_request_id", nullable = false, updatable = false) private UUID leaveRequestId;
    @Column(name = "student_profile_id", nullable = false, updatable = false) private UUID studentProfileId;
    @Column(name = "action", nullable = false, length = 32, updatable = false) private String action;
    @Column(name = "from_status", length = 28, updatable = false) private String fromStatus;
    @Column(name = "to_status", nullable = false, length = 28, updatable = false) private String toStatus;
    @Column(name = "reason", length = 500, updatable = false) private String reason;
    @Column(name = "actor_user_id", nullable = false, updatable = false) private UUID actorUserId;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    @PrePersist void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
