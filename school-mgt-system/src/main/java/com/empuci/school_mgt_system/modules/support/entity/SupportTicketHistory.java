package com.empuci.school_mgt_system.modules.support.entity;

import com.empuci.school_mgt_system.modules.support.enums.HistoryAction;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Append-only (also enforced by a database trigger). Every column is non-updatable. */
@Entity
@Table(name = "support_ticket_history")
@Getter
@Setter
@NoArgsConstructor
public class SupportTicketHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, updatable = false, length = 20)
    private SenderType actorType;

    @Column(name = "actor_id", nullable = false, updatable = false)
    private UUID actorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 30)
    private HistoryAction action;

    @Column(name = "old_value", updatable = false, length = 100)
    private String oldValue;

    @Column(name = "new_value", updatable = false, length = 100)
    private String newValue;

    @Column(updatable = false, length = 1000)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
