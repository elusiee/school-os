package com.empuci.school_mgt_system.modules.reports.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "report_jobs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReportJob {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "organization_id") private Organization organization;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "branch_id") private Branch branch;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "requested_by") private User requestedBy;
    @Column(name = "report_type", nullable = false, length = 80) private String reportType;
    @Column(columnDefinition = "TEXT") private String parameters;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) @Builder.Default private ReportStatus status = ReportStatus.COMPLETED;
    @Column(name = "created_at", nullable = false, updatable = false) @Builder.Default private Instant createdAt = Instant.now();
    @Column(name = "completed_at") private Instant completedAt;
    public enum ReportStatus { QUEUED, COMPLETED, FAILED }
}
