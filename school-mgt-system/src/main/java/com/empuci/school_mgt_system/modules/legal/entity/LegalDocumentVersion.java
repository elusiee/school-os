package com.empuci.school_mgt_system.modules.legal.entity;

import com.empuci.school_mgt_system.modules.legal.enums.VersionStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Editable while DRAFT. Once published, the database trigger refuses any change to the text. */
@Entity
@Table(name = "legal_document_versions")
@Getter
@Setter
@NoArgsConstructor
public class LegalDocumentVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "version_label", nullable = false, length = 30)
    private String versionLabel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private VersionStatus status = VersionStatus.DRAFT;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "rendered_content", columnDefinition = "TEXT")
    private String renderedContent;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Column(name = "change_summary", length = 1000)
    private String changeSummary;

    @Column(name = "effective_date")
    private LocalDate effectiveDate;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "published_by")
    private UUID publishedBy;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
