package com.empuci.school_mgt_system.modules.academic.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.empuci.school_mgt_system.security.TenantScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "class_sections")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class ClassSection implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

//    @Column(name = "class_id", nullable = false)
//    private UUID classId;
//
//    @Column(name = "branch_id", nullable = false)
//    private UUID branchId;
//
//    @Column(name = "organization_id", nullable = false, updatable = false)
//    private UUID organizationId;
//
//    @Column(name = "academic_session_id", nullable = false)
//    private UUID academicSessionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id", nullable = false)
    @JsonIgnore
    private Classes classes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id", nullable = false)
    @JsonIgnore
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    @JsonIgnore
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "academic_session_id", nullable = false)
    @JsonIgnore
    private AcademicSession academicSession;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_teacher_id")
    @JsonIgnore
    private User classTeacher; // Points to users table

    @OneToMany(mappedBy = "classSection", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    @Builder.Default
    private List<ClassSectionSubject> sectionSubjects = new ArrayList<>();

    @Column(nullable = false, length = 50)
    private String name;

//    @Column(name = "class_teacher_id")
//    private UUID classTeacherId;

    @Builder.Default
    private Integer capacity = 40;

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    @Override
    public UUID getOrganizationId() {
        return organization == null ? null : organization.getId();
    }

    @Override
    public void setOrganizationId(UUID organizationId) {
        if (organization != null && organization.getId().equals(organizationId)) {
            return;
        }
        if (organizationId == null) {
            organization = null;
        } else {
            Organization reference = new Organization();
            reference.setId(organizationId);
            organization = reference;
        }
    }
}
