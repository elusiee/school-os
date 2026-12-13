package com.empuci.school_mgt_system.modules.careers.evaluation.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "career_evaluation_criterion", uniqueConstraints = {
        @UniqueConstraint(name = "uq_career_eval_criterion_order", columnNames = {"template_version_id", "display_order"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareerEvaluationCriterion {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_version_id", nullable = false)
    private CareerEvaluationTemplateVersion templateVersion;

    @Column(nullable = false, length = 500)
    private String label;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private int displayOrder;

    @Column(nullable = false)
    @Builder.Default
    private boolean required = true;

    @Column(precision = 7, scale = 4)
    private BigDecimal weight;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
