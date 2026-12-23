package com.empuci.school_mgt_system.modules.academic.curriculum.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "curriculum_scheme_items", uniqueConstraints = {
        @UniqueConstraint(name = "uq_curriculum_scheme_items_week_id", columnNames = {
                "organization_id", "revision_id", "week_id", "id"
        })
})
@Getter
@Setter
@NoArgsConstructor
public class CurriculumSchemeItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "revision_id", nullable = false, updatable = false)
    private UUID revisionId;

    @Column(name = "week_id", nullable = false, updatable = false)
    private UUID weekId;

    @Column(name = "parent_item_id")
    private UUID parentItemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 12)
    private CurriculumItemType itemType;

    @Column(name = "item_order", nullable = false)
    private int itemOrder;

    @Column(name = "title", nullable = false, length = 240)
    private String title;

    @Column(name = "description")
    private String description;

    @Column(name = "teaching_notes")
    private String teachingNotes;
}
