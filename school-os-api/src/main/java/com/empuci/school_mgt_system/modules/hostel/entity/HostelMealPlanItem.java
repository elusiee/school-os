package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "hostel_meal_plan_items")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelMealPlanItem {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "meal_plan_id", nullable = false, updatable = false) private UUID mealPlanId;
    @Column(name = "meal_type_id", nullable = false, updatable = false) private UUID mealTypeId;
}
