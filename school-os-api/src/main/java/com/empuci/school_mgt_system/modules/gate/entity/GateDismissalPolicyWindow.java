package com.empuci.school_mgt_system.modules.gate.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "gate_dismissal_policy_windows")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class GateDismissalPolicyWindow {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gate_configuration_id", nullable = false)
    private GateConfiguration gateConfiguration;

    @Column(name = "day_of_week", nullable = false)
    private Integer dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;
}
