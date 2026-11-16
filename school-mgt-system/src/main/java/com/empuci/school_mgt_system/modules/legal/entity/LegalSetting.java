package com.empuci.school_mgt_system.modules.legal.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "legal_settings")
@Getter
@Setter
@NoArgsConstructor
public class LegalSetting {

    @Id
    @Column(name = "setting_key", length = 60)
    private String settingKey;

    /** null = not set (blocks publishing); empty string = deliberately empty. */
    @Column(name = "setting_value", columnDefinition = "TEXT")
    private String settingValue;

    @Column(length = 400)
    private String description;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
