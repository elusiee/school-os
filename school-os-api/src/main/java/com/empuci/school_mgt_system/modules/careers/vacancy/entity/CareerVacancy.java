package com.empuci.school_mgt_system.modules.careers.vacancy.entity;

import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "career_vacancy")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CareerVacancy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 120)
    private String department;

    @Column(name = "job_category", length = 120)
    private String jobCategory;

    @Column(name = "employment_type", nullable = false, length = 50)
    private String employmentType;

    @Column(name = "work_mode", length = 30)
    private String workMode;

    @Column(length = 200)
    private String location;

    @Column(length = 500)
    private String summary;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String requirements;

    @Column(columnDefinition = "TEXT")
    private String responsibilities;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private CareerVacancyStatus status = CareerVacancyStatus.DRAFT;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "closes_at")
    private Instant closesAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public boolean isPubliclyVisible(Instant now) {
        return status == CareerVacancyStatus.PUBLISHED
                && (closesAt == null || closesAt.isAfter(now))
                && (publishedAt == null || !publishedAt.isAfter(now));
    }
}
