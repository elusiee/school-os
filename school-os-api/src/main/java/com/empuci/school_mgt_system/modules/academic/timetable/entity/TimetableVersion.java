package com.empuci.school_mgt_system.modules.academic.timetable.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "timetable_versions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TimetableVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "timetable_id", nullable = false)
    @JsonIgnore
    private Timetable timetable;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private TimetableVersionStatus status = TimetableVersionStatus.DRAFT;

    /** Immutable copy of the period definitions used by this version. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "period_snapshot", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> periodSnapshot = new ArrayList<>();

    @Column(name = "validated_at")
    private OffsetDateTime validatedAt;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "published_by")
    @JsonIgnore
    private User publishedBy;

    @Column(name = "superseded_at")
    private OffsetDateTime supersededAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    @JsonIgnore
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;

    @Version
    @Column(name = "row_version", nullable = false)
    private Long rowVersion;

    @OneToMany(mappedBy = "version", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    @Builder.Default
    private List<TimetableEntry> entries = new ArrayList<>();

    public boolean isDraft() {
        return status == TimetableVersionStatus.DRAFT;
    }

    public static Map<String, Object> periodSnapshotOf(TimetablePeriod period) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", period.getId().toString());
        row.put("name", period.getName());
        row.put("sequence", period.getSequence());
        row.put("startTime", period.getStartTime().toString());
        row.put("endTime", period.getEndTime().toString());
        row.put("isBreak", Boolean.TRUE.equals(period.getIsBreak()));
        return row;
    }
}
