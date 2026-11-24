package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * TOTP state for one platform administrator. Stored in the admin database and
 * bound to {@code platform-admin:<adminId>} by the secret cipher.
 */
@Entity
@Table(name = "platform_admin_two_factor_auth")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformAdminTwoFactorAuth {

    @Id
    @Column(name = "admin_id", nullable = false, updatable = false)
    private UUID adminId;

    @Column(name = "secret_ciphertext", columnDefinition = "text")
    private String secretCiphertext;

    @Column(name = "pending_secret_ciphertext", columnDefinition = "text")
    private String pendingSecretCiphertext;

    @Column(name = "pending_expires_at")
    private Instant pendingExpiresAt;

    @Builder.Default
    @Column(name = "enabled", nullable = false)
    private boolean enabled = false;

    @Column(name = "last_accepted_time_step")
    private Long lastAcceptedTimeStep;

    @Column(name = "enabled_at")
    private Instant enabledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
