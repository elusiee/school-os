package com.empuci.school_mgt_system.common.notification.model;

import com.empuci.school_mgt_system.common.notification.dto.MessageChannel;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One (channel, recipient) delivery of a broadcast. The worker only ever
 * re-sends deliveries that are not SENT, so retries never double-message anyone.
 */
@Entity
@Table(name = "announcement_broadcast_deliveries")
@Getter
@Setter
@NoArgsConstructor
public class AnnouncementDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "broadcast_id", nullable = false)
    private UUID broadcastId;

    /** EMAIL, SMS, WHATSAPP or IN_APP (never ALL). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageChannel channel;

    /** E-mail address, phone number, or (for IN_APP) the target role name. */
    @Column(nullable = false, length = 320)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DeliveryStatus status = DeliveryStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(length = 40)
    private String provider;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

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

    public enum DeliveryStatus {
        PENDING,
        SENT,
        FAILED
    }
}
