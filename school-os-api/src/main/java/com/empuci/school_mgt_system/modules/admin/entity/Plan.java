package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "plans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 100)
    private String code;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Builder.Default
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal price = BigDecimal.ZERO;

    @Builder.Default
    @Column(nullable = false, length = 10)
    private String currency = "NGN";

    @Builder.Default
    @Column(name = "billing_interval", nullable = false, length = 30)
    private String billingInterval = "MONTHLY";

    @Column(name = "max_users")
    private Integer maxUsers;

    @Column(name = "max_branches")
    private Integer maxBranches;

    @Column(name = "max_students")
    private Integer maxStudents;

    @Column(name = "storage_limit_mb")
    private Long storageLimitMb;

    @Column(name = "ai_credits")
    private Integer aiCredits;

    /** Per-currency price overrides, keyed by ISO currency code. */
    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "prices", columnDefinition = "jsonb", nullable = false)
    private Map<String, BigDecimal> prices = Map.of();

    @Builder.Default
    @Column(name = "support_level", nullable = false, length = 40)
    private String supportLevel = "STANDARD";

    @Builder.Default
    @Column(name = "trial_eligible", nullable = false)
    private Boolean trialEligible = false;

    @Column(name = "academic_session_months")
    private Integer academicSessionMonths;

    @Builder.Default
    @Column(name = "billing_arrangement", nullable = false, length = 40)
    private String billingArrangement = "FULL_UPFRONT";

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Builder.Default
    @Column(name = "is_public", nullable = false)
    private Boolean isPublic = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
