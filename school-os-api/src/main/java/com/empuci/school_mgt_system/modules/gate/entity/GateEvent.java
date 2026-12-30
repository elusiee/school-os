package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.gate.enums.GateClassification;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "gate_events")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class GateEvent {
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_profile_id", nullable = false)
    @JsonIgnore
    private StudentProfile studentProfile;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20)
    private GateEventType eventType;

    @Column(name = "event_time", nullable = false)
    private Instant eventTime;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gate_location_id")
    @JsonIgnore
    private GateLocation gateLocation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by")
    @JsonIgnore
    private User recordedByUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20)
    private GateEventMethod method;

    @Enumerated(EnumType.STRING)
    @Column(name = "classification", length = 30)
    private GateClassification classification;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dismissal_authorization_id")
    @JsonIgnore
    private StudentDismissalAuthorization dismissalAuthorization;

    @Column(name = "dismissal_decision_code", length = 40)
    private String dismissalDecisionCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "dismissal_decision_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> dismissalDecisionSnapshot;
}
