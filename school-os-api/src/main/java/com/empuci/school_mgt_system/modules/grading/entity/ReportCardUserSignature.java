package com.empuci.school_mgt_system.modules.grading.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "report_card_user_signatures")
@Getter
@Setter
@NoArgsConstructor
public class ReportCardUserSignature {
    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "signature_mode", nullable = false, length = 12)
    private String signatureMode = "DEFAULT";

    @Column(name = "signature_asset_id")
    private UUID signatureAssetId;

    @Column(name = "configuration_version", nullable = false)
    private long configurationVersion = 1;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
