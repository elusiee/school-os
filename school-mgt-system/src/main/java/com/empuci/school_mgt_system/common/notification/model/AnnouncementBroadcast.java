package com.empuci.school_mgt_system.common.notification.model;

import com.empuci.school_mgt_system.common.notification.dto.MessageChannel;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One announcement. Lifecycle (see V40 migration):
 *
 * <pre>
 * DRAFT --send--> PENDING --worker claims--> PROCESSING --> COMPLETED
 *                    ^                            |------> PARTIALLY_FAILED
 *                    |-------- retry/back-off ----|------> FAILED
 * </pre>
 */
@Entity
@Table(
        name = "announcement_broadcasts",
        indexes = {
                @Index(
                        name = "idx_announcement_broadcasts_org_created",
                        columnList = "organization_id, created_at"
                ),
                @Index(
                        name = "idx_announcement_broadcasts_branch_created",
                        columnList = "organization_id, branch_id, created_at"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class AnnouncementBroadcast {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @JsonIgnore
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    @JsonIgnore
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    @JsonIgnore
    private User createdBy;

    @Column(length = 255)
    private String title;

    /** Raw message. {{placeholders}} are rendered by the worker at send time. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageChannel channel;

    @Column(name = "email_template_name", length = 100)
    private String emailTemplateName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "recipient_tokens", nullable = false, columnDefinition = "jsonb")
    private List<String> recipientTokens = List.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "template_variables", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> templateVariables = Map.of();

    /** Values for {{placeholders}} supplied by the sender. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "custom_variables", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> customVariables = Map.of();

    /** Attachment METADATA only (name, type, size). Bytes live in announcement_broadcast_attachments. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<Map<String, Object>> attachments = List.of();

    @Enumerated(EnumType.STRING)
    @Column(name = "dispatch_status", nullable = false, length = 24)
    private BroadcastStatus dispatchStatus = BroadcastStatus.DRAFT;

    /** Human-readable outcome / last failure summary. NULL once COMPLETED. */
    @Column(name = "dispatch_error", columnDefinition = "TEXT")
    private String dispatchError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Set when the broadcast reaches a final state (COMPLETED / PARTIALLY_FAILED / FAILED). */
    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    /** First time a worker began delivering this broadcast. */
    @Column(name = "delivery_started_at")
    private Instant deliveryStartedAt;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "claim_token")
    private UUID claimToken;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    /** When a re-queued broadcast becomes eligible again (back-off). */
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "scheduled_for", nullable = false)
    private java.time.Instant scheduledFor;


    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public enum BroadcastStatus {
        DRAFT,
        SCHEDULED,
        PENDING,
        PROCESSING,
        COMPLETED,
        PARTIALLY_FAILED,
        FAILED
    }
}
