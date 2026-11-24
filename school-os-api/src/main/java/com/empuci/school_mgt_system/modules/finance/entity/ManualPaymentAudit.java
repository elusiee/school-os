package com.empuci.school_mgt_system.modules.finance.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "manual_payment_audits")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ManualPaymentAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String note;

    @Column(name = "logged_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant loggedAt = Instant.now();

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id", nullable = false)
    private Transaction transaction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "accountant_user_id", nullable = false)
    private User accountant; // Maps to your users entity table
}
