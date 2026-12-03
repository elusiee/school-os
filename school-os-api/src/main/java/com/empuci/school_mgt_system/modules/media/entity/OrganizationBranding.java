package com.empuci.school_mgt_system.modules.media.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "organization_branding")
@Getter
@Setter
@NoArgsConstructor
public class OrganizationBranding {

    @Id
    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "logo_asset_id")
    private UUID logoAssetId;

    @Column(name = "stamp_asset_id")
    private UUID stampAssetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "student_id_card_config", columnDefinition = "jsonb")
    private Map<String, Object> studentIdCardConfig;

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
