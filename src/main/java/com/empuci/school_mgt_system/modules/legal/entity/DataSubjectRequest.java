package com.empuci.school_mgt_system.modules.legal.entity;

import com.empuci.school_mgt_system.modules.legal.enums.Relationship;
import com.empuci.school_mgt_system.modules.legal.enums.RequestStatus;
import com.empuci.school_mgt_system.modules.legal.enums.RequestType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "data_subject_requests")
@Getter
@Setter
@NoArgsConstructor
public class DataSubjectRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false, length = 20)
    private String reference;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "requester_name", nullable = false, length = 120)
    private String requesterName;

    @Column(name = "requester_email", nullable = false, length = 254)
    private String requesterEmail;

    @Column(name = "requester_phone", length = 40)
    private String requesterPhone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Relationship relationship;

    @Column(name = "school_name", length = 200)
    private String schoolName;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 15)
    private RequestType requestType;

    @Column(columnDefinition = "TEXT")
    private String details;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status = RequestStatus.RECEIVED;

    @Column(name = "identity_verified", nullable = false)
    private boolean identityVerified;

    /** Platform admin id (admin database, no foreign key). */
    @Column(name = "assigned_to")
    private UUID assignedTo;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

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
