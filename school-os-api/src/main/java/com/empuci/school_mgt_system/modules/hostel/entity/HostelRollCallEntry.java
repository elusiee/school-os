package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_roll_call_entries")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelRollCallEntry {
    public enum EntryStatus { EXPECTED, PRESENT, ABSENT, APPROVED_LEAVE, EXCUSED, PENDING_VERIFICATION }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "session_id", nullable = false, updatable = false) private UUID sessionId;
    @Column(name = "student_profile_id", nullable = false, updatable = false) private UUID studentProfileId;
    @Column(name = "allocation_id") private UUID allocationId;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 28) @Builder.Default private EntryStatus status = EntryStatus.EXPECTED;
    @Column(name = "recorded_by") private UUID recordedBy;
    @Column(name = "recorded_at") private Instant recordedAt;
    @Column(name = "notes", length = 500) private String notes;
    @Version @Column(name = "version", nullable = false) @Builder.Default private Long version = 0L;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (status == null) status = EntryStatus.EXPECTED;
        if (version == null) version = 0L;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
