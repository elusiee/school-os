package com.empuci.school_mgt_system.modules.media.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Append-only access audit log for restricted attachments (enforced by PostgreSQL trigger
 * {@code trg_restricted_attachment_access_logs_append_only}, ERRCODE 55000).
 */
@Entity
@Table(name = "restricted_attachment_access_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RestrictedAttachmentAccessLog {

    public enum Action {
        UPLOAD,
        VIEW_META,
        DOWNLOAD,
        DELETE,
        DENIED
    }

    public enum Outcome {
        ALLOWED,
        DENIED,
        FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", updatable = false)
    private UUID branchId;

    @Column(name = "attachment_id", nullable = false, updatable = false)
    private UUID attachmentId;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30, updatable = false)
    private Action action;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 20, updatable = false)
    private Outcome outcome;

    @Column(name = "request_ip", length = 100, updatable = false)
    private String requestIp;

    @Column(name = "user_agent", length = 512, updatable = false)
    private String userAgent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
