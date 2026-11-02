package com.empuci.school_mgt_system.modules.finance.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_adjustments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PaymentAdjustment {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "organization_id")
    private Organization organization;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "branch_id")
    private Branch branch;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "transaction_id")
    private Transaction transaction;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "created_by")
    private User createdBy;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private AdjustmentType type;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;
    @Builder.Default
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public enum AdjustmentType { REVERSAL, REFUND }
}