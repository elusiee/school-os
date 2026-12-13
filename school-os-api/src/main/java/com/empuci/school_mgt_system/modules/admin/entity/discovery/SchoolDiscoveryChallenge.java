package com.empuci.school_mgt_system.modules.admin.entity.discovery;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Technical pre-authentication challenge. Stores only a keyed email identifier
 * and a keyed hash of the one-time code — never a raw email address or code.
 */
@Entity
@Table(name = "school_discovery_challenges")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SchoolDiscoveryChallenge {

    @Id
    private UUID id;

    @Column(name = "email_hmac", nullable = false, length = 128)
    private String emailHmac;

    @Column(name = "key_version", nullable = false, length = 16)
    private String keyVersion;

    @Column(name = "code_hmac", nullable = false, length = 128)
    private String codeHmac;

    @Column(nullable = false)
    @Builder.Default
    private Integer attempts = 0;

    @Column(name = "code_consumed_at")
    private Instant codeConsumedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "sends_day", nullable = false)
    private LocalDate sendsDay;

    @Column(name = "sends_today", nullable = false)
    @Builder.Default
    private Integer sendsToday = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
