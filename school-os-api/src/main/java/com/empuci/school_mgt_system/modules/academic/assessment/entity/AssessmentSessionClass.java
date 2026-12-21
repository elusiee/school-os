package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "assessment_session_classes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssessmentSessionClass {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    @JsonIgnore
    private AssessmentSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_section_id", nullable = false)
    @JsonIgnore
    private ClassSection classSection;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_config_id")
    @JsonIgnore
    private AssessmentConfig assessmentConfig;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_mode_snapshot", nullable = false, length = 20)
    @Builder.Default
    private AssessmentDeliveryMode deliveryModeSnapshot = AssessmentDeliveryMode.PAPER;

    @Enumerated(EnumType.STRING)
    @Column(name = "aggregation_policy_snapshot", nullable = false, length = 20)
    @Builder.Default
    private AssessmentAggregationPolicy aggregationPolicySnapshot =
            AssessmentAggregationPolicy.SINGLE;
}
