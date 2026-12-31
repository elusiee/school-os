package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_dietary_access_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelDietaryAccessLog {
    public enum Action { VIEW, CREATE, UPDATE, DENIED }
    public enum Outcome { ALLOWED, DENIED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "dietary_requirement_id", updatable = false) private UUID dietaryRequirementId;
    @Column(name = "student_profile_id", nullable = false, updatable = false) private UUID studentProfileId;
    @Column(name = "actor_user_id", nullable = false, updatable = false) private UUID actorUserId;
    @Enumerated(EnumType.STRING) @Column(name = "action", nullable = false, length = 24, updatable = false) private Action action;
    @Enumerated(EnumType.STRING) @Column(name = "outcome", nullable = false, length = 16, updatable = false) private Outcome outcome;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    @PrePersist void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
