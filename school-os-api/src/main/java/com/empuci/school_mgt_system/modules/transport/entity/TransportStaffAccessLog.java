package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transport_staff_access_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportStaffAccessLog {

    public enum Action { VIEW_CREDENTIALS, MANAGE_CREDENTIAL, UPLOAD_DOC, LIST_DOCS, DOWNLOAD_DOC, DENIED }
    public enum Outcome { ALLOWED, DENIED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "staff_profile_id")
    private UUID staffProfileId;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Action action;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Outcome outcome;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @PrePersist
    void onCreate() {
        if (recordedAt == null) recordedAt = Instant.now();
    }
}
