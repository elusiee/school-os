package com.empuci.school_mgt_system.modules.grading.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "score_override_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ScoreOverrideLog {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "previous_score", nullable = false)
    private BigDecimal previousScore;

    @Column(name = "new_score", nullable = false)
    private BigDecimal newScore;

    @Column(nullable = false)
    private String reason;

    @Column(name = "logged_at", nullable = false)
    @Builder.Default
    private Instant loggedAt = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_score_id", nullable = false)
    private StudentScore studentScore;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "overridden_by", nullable = false)
    private User administrator; // Maps to users table

}
