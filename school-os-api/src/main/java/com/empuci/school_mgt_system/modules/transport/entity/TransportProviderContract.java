package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transport_provider_contracts")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportProviderContract {

    public enum Status { DRAFT, ACTIVE, SUSPENDED, EXPIRED, TERMINATED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "provider_id", nullable = false)
    private UUID providerId;

    @Column(name = "contract_reference", nullable = false, length = 80)
    private String contractReference;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private Status status = Status.DRAFT;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "renewal_date")
    private LocalDate renewalDate;

    @Column(name = "renewal_notice_days")
    private Integer renewalNoticeDays;

    @Column(name = "service_scope_notes")
    private String serviceScopeNotes;

    @Column(name = "document_attachment_id")
    private UUID documentAttachmentId;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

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
