package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "hostel_meal_schedules")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelMealSchedule {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "meal_type_id", nullable = false) private UUID mealTypeId;
    @Column(name = "name", nullable = false, length = 120) private String name;
    @Column(name = "start_time", nullable = false) private LocalTime startTime;
    @Column(name = "end_time", nullable = false) private LocalTime endTime;
    @Column(name = "service_location", length = 150) private String serviceLocation;
    @Column(name = "days_of_week", nullable = false, length = 32) @Builder.Default private String daysOfWeek = "1,2,3,4,5,6,7";
    @Column(name = "is_active", nullable = false) @Builder.Default private Boolean active = true;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (daysOfWeek == null || daysOfWeek.isBlank()) daysOfWeek = "1,2,3,4,5,6,7";
        if (active == null) active = true;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
