package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "gate_dismissal_policy_classes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class GateDismissalPolicyClass {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gate_configuration_id", nullable = false)
    private GateConfiguration gateConfiguration;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private Classes classes;
}
