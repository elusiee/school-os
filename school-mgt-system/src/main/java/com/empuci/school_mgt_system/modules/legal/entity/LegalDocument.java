package com.empuci.school_mgt_system.modules.legal.entity;

import com.empuci.school_mgt_system.modules.legal.enums.AcceptanceScope;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "legal_documents")
@Getter
@Setter
@NoArgsConstructor
public class LegalDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "doc_key", nullable = false, updatable = false, length = 60)
    private String docKey;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 30)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "acceptance_scope", nullable = false, length = 15)
    private AcceptanceScope acceptanceScope = AcceptanceScope.NONE;

    @Column(name = "requires_acceptance", nullable = false)
    private boolean requiresAcceptance;

    @Column(name = "is_public", nullable = false)
    private boolean publicDocument = true;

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
