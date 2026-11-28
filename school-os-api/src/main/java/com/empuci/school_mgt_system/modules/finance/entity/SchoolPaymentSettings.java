package com.empuci.school_mgt_system.modules.finance.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** One organization's payment configuration, scoped entirely to the school DB. */
@Entity
@Table(name = "school_payment_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SchoolPaymentSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, unique = true)
    private UUID organizationId;

    @Builder.Default
    @Column(name = "manual_payment_enabled", nullable = false)
    private boolean manualPaymentEnabled = true;

    @Column(name = "bank_name")
    private String bankName;

    @Column(name = "account_name")
    private String accountName;

    @Column(name = "account_number")
    private String accountNumber;

    @Column(name = "payment_instructions", columnDefinition = "TEXT")
    private String paymentInstructions;

    /** Free-form transfer details: bank, account, routing and any instructions. */
    @Column(name = "bank_details", columnDefinition = "TEXT")
    private String bankDetails;

    @Builder.Default
    @Column(name = "payment_provider", nullable = false, length = 30)
    private String paymentProvider = "PAYSTACK";

    /** Encrypted at rest with SecretCipher; never exposed by the API. */
    @Column(name = "paystack_secret_key", columnDefinition = "TEXT")
    private String paystackSecretKey;

    @Column(name = "paystack_public_key")
    private String paystackPublicKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
