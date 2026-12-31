package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_welfare_case_history")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelWelfareCaseHistory {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "case_id", nullable = false, updatable = false) private UUID caseId;
    @Column(name = "action", nullable = false, length = 32, updatable = false) private String action;
    @Column(name = "from_status", length = 24, updatable = false) private String fromStatus;
    @Column(name = "to_status", nullable = false, length = 24, updatable = false) private String toStatus;
    @Column(name = "note", length = 500, updatable = false) private String note;
    @Column(name = "actor_user_id", nullable = false, updatable = false) private UUID actorUserId;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    @PrePersist void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
