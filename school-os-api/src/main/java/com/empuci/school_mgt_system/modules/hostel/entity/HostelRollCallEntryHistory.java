package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_roll_call_entry_history")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelRollCallEntryHistory {
    public enum Action { INITIALISED, RECORDED, CORRECTED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "entry_id", nullable = false, updatable = false) private UUID entryId;
    @Column(name = "session_id", nullable = false, updatable = false) private UUID sessionId;
    @Column(name = "student_profile_id", nullable = false, updatable = false) private UUID studentProfileId;
    @Enumerated(EnumType.STRING) @Column(name = "action", nullable = false, length = 24, updatable = false) private Action action;
    @Enumerated(EnumType.STRING) @Column(name = "from_status", length = 28, updatable = false) private HostelRollCallEntry.EntryStatus fromStatus;
    @Enumerated(EnumType.STRING) @Column(name = "to_status", nullable = false, length = 28, updatable = false) private HostelRollCallEntry.EntryStatus toStatus;
    @Column(name = "reason", length = 500, updatable = false) private String reason;
    @Column(name = "actor_user_id", nullable = false, updatable = false) private UUID actorUserId;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    @PrePersist void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
}
