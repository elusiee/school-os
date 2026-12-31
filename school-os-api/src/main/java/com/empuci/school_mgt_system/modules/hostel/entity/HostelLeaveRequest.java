package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_leave_requests")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelLeaveRequest {
    public enum LeaveType { DAY_EXEAT, WEEKEND, MEDICAL, FAMILY, EMERGENCY, OTHER }
    /** Intentionally excludes DEPARTED/RETURNED pending D8 Gate linkage contract approval. */
    public enum Status { DRAFT, PENDING_GUARDIAN_AUTH, PENDING_REVIEW, PENDING_APPROVAL, APPROVED, REJECTED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "student_profile_id", nullable = false, updatable = false) private UUID studentProfileId;
    @Column(name = "allocation_id", nullable = false, updatable = false) private UUID allocationId;
    @Enumerated(EnumType.STRING) @Column(name = "leave_type", nullable = false, length = 28) private LeaveType leaveType;
    @Column(name = "reason", nullable = false, columnDefinition = "TEXT") private String reason;
    @Column(name = "destination", length = 250) private String destination;
    @Column(name = "contact_phone", length = 50) private String contactPhone;
    @Column(name = "expected_departure_at", nullable = false) private Instant expectedDepartureAt;
    @Column(name = "expected_return_at", nullable = false) private Instant expectedReturnAt;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 28) @Builder.Default private Status status = Status.DRAFT;
    @Column(name = "guardian_auth_required", nullable = false) @Builder.Default private Boolean guardianAuthRequired = true;
    @Column(name = "guardian_authorised_by_name", length = 150) private String guardianAuthorisedByName;
    @Column(name = "guardian_authorised_at") private Instant guardianAuthorisedAt;
    @Column(name = "guardian_auth_note", length = 500) private String guardianAuthNote;
    @Column(name = "requested_by", nullable = false, updatable = false) private UUID requestedBy;
    @Column(name = "reviewed_by") private UUID reviewedBy;
    @Column(name = "reviewed_at") private Instant reviewedAt;
    @Column(name = "approved_by") private UUID approvedBy;
    @Column(name = "approved_at") private Instant approvedAt;
    @Column(name = "decision_note", length = 500) private String decisionNote;
    @Version @Column(name = "version", nullable = false) @Builder.Default private Long version = 0L;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (status == null) status = Status.DRAFT;
        if (guardianAuthRequired == null) guardianAuthRequired = true;
        if (version == null) version = 0L;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
