package com.empuci.school_mgt_system.modules.academic.entity;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "academic_sessions", uniqueConstraints = {
        @UniqueConstraint(name = "uq_academic_sessions_org_name", columnNames = {"organization_id", "name"})
})
public class AcademicSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "is_current")
    private Boolean isCurrent;

    @Column(name = "is_archived", nullable = false)
    @Builder.Default
    private Boolean isArchived = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    @JsonIgnore
    private Organization organization;

    @OneToMany(mappedBy = "academicSession", cascade = CascadeType.ALL)
    @JsonIgnore
    @Builder.Default
    private List<Term> terms = new ArrayList<>();
}
