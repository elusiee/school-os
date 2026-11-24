package com.empuci.school_mgt_system.modules.grading.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "result_override_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ResultOverrideLog {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "term_result_id", nullable = false)
    private TermResult termResult;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "overridden_by", nullable = false)
    private User administrator;
    @Column(name = "previous_total", nullable = false, precision = 6, scale = 2)
    private BigDecimal previousTotal;
    @Column(name = "new_total", nullable = false, precision = 6, scale = 2)
    private BigDecimal newTotal;
    @Column(nullable = false)
    private String reason;
    @Column(name = "logged_at", nullable = false)
    private Instant loggedAt;
}
