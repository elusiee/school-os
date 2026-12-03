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
@Table(name = "report_card_branch_signatories")
@Getter
@Setter
@NoArgsConstructor
public class ReportCardBranchSignatory {
    @Id
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "head_teacher_user_id")
    private UUID headTeacherUserId;

    @Column(nullable = false, length = 80)
    private String title = "Principal";

    @Column(name = "signature_mode", nullable = false, length = 12)
    private String signatureMode = "DEFAULT";

    @Column(name = "signature_asset_id")
    private UUID signatureAssetId;

    @Column(name = "configuration_version", nullable = false)
    private long configurationVersion = 1;

    @Column(name = "is_locked", nullable = false)
    private boolean locked;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
