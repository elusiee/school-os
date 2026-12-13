package com.empuci.school_mgt_system.modules.academic.scheduling.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.empuci.school_mgt_system.security.TenantScoped;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Per-branch public visibility controls. Every flag defaults to false; publishing a schedule
 * never turns public access on.
 */
@Entity
@Table(name = "schedule_public_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(TenantEntityListener.class)
public class SchedulePublicSettings implements TenantScoped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    @JsonIgnore
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id", nullable = false)
    @JsonIgnore
    private Branch branch;

    @Column(name = "public_timetable_enabled", nullable = false)
    @Builder.Default
    private Boolean publicTimetableEnabled = false;

    @Column(name = "public_show_teacher_names", nullable = false)
    @Builder.Default
    private Boolean publicShowTeacherNames = false;

    @Column(name = "public_show_room_names", nullable = false)
    @Builder.Default
    private Boolean publicShowRoomNames = false;

    @Column(name = "public_timetable_search_engine_indexing", nullable = false)
    @Builder.Default
    private Boolean publicTimetableSearchEngineIndexing = false;

    @Column(name = "public_assessments_enabled", nullable = false)
    @Builder.Default
    private Boolean publicAssessmentsEnabled = false;

    @Column(name = "public_assessments_show_invigilator_names", nullable = false)
    @Builder.Default
    private Boolean publicAssessmentsShowInvigilatorNames = false;

    @Column(name = "public_assessments_show_venues", nullable = false)
    @Builder.Default
    private Boolean publicAssessmentsShowVenues = false;

    @Column(name = "public_assessments_search_engine_indexing", nullable = false)
    @Builder.Default
    private Boolean publicAssessmentsSearchEngineIndexing = false;

    @Column(name = "public_forms_enabled", nullable = false)
    @Builder.Default
    private Boolean publicFormsEnabled = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    @JsonIgnore
    private User updatedBy;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Override
    public UUID getOrganizationId() {
        return organization == null ? null : organization.getId();
    }

    @Override
    public void setOrganizationId(UUID organizationId) {
        if (organizationId == null) {
            organization = null;
            return;
        }
        Organization reference = new Organization();
        reference.setId(organizationId);
        organization = reference;
    }
}
