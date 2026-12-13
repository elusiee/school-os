package com.empuci.school_mgt_system.modules.careers.onboarding.entity;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "career_onboarding_template_category")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareerOnboardingTemplateCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_version_id", nullable = false)
    private CareerOnboardingTemplateVersion templateVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;
}
