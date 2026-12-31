package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "hostel_meal_attendance_events")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelMealAttendanceEvent {
    public enum Status { CONSUMED, DECLINED, ABSENT, EXCUSED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "student_profile_id", nullable = false, updatable = false) private UUID studentProfileId;
    @Column(name = "meal_schedule_id", nullable = false, updatable = false) private UUID mealScheduleId;
    @Column(name = "meal_type_id", nullable = false, updatable = false) private UUID mealTypeId;
    @Column(name = "service_date", nullable = false, updatable = false) private LocalDate serviceDate;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 20) private Status status;
    @Column(name = "entitlement_verified", nullable = false) @Builder.Default private Boolean entitlementVerified = false;
    @Column(name = "recorded_by", nullable = false, updatable = false) private UUID recordedBy;
    @Column(name = "recorded_at", nullable = false, updatable = false) private Instant recordedAt;
    @Column(name = "operation_id", length = 128, updatable = false) private String operationId;
    @Column(name = "notes", length = 500) private String notes;

    @PrePersist void onCreate() {
        if (recordedAt == null) recordedAt = Instant.now();
        if (entitlementVerified == null) entitlementVerified = false;
    }
}
