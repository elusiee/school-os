package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transport_staff_credentials")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportStaffCredential {

    public enum CredentialType {
        DRIVERS_LICENCE, PSV_PERMIT, MEDICAL_CLEARANCE,
        BACKGROUND_CHECK, FIRST_AID, DEFENSIVE_DRIVING, OTHER
    }
    public enum VerificationStatus { PENDING, VERIFIED, EXPIRED, REJECTED, REVOKED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "staff_profile_id", nullable = false)
    private UUID staffProfileId;

    @Enumerated(EnumType.STRING)
    @Column(name = "credential_type", nullable = false, length = 40)
    private CredentialType credentialType;

    @Column(name = "issuing_jurisdiction", length = 120)
    private String issuingJurisdiction;

    @Column(name = "credential_number_masked", length = 60)
    private String credentialNumberMasked;

    @Column(name = "issued_date")
    private LocalDate issuedDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "is_mandatory", nullable = false)
    @Builder.Default
    private Boolean isMandatory = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 24)
    @Builder.Default
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    @Column(name = "attachment_id")
    private UUID attachmentId;

    @Column(name = "verified_by")
    private UUID verifiedBy;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "verification_notes", length = 400)
    private String verificationNotes;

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
