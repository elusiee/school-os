package com.empuci.school_mgt_system.modules.academic.curriculum.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "curriculum_scheme_weeks", uniqueConstraints = {
        @UniqueConstraint(name = "uq_curriculum_scheme_weeks_revision_id", columnNames = {
                "organization_id", "revision_id", "id"
        }),
        @UniqueConstraint(name = "uq_curriculum_scheme_weeks_order", columnNames = {"revision_id", "week_order"})
})
@Getter
@Setter
@NoArgsConstructor
public class CurriculumSchemeWeek {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "revision_id", nullable = false, updatable = false)
    private UUID revisionId;

    @Column(name = "week_order", nullable = false)
    private int weekOrder;

    @Column(name = "label", nullable = false, length = 100)
    private String label;

    @Column(name = "description")
    private String description;
}
