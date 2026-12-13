package com.empuci.school_mgt_system.modules.forms.entity;

import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.empuci.school_mgt_system.security.TenantScoped;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A school's form definition. Two rows per school are built in (USER_REGISTRATION and
 * STUDENT_ONBOARDING) and describe the custom fields that extend users and student_profiles; any number of
 * STANDALONE rows describe surveys, event forms and the like.
 */
@Entity
@Table(name = "custom_forms")
@EntityListeners(TenantEntityListener.class)
public class CustomForm implements TenantScoped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, updatable = false, length = 30)
    private FormPurpose purpose;

    @Column(name = "slug", nullable = false, updatable = false, length = 100)
    private String slug;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private FormStatus status = FormStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_mode", nullable = false, length = 20)
    private FormAccessMode accessMode = FormAccessMode.PRIVATE;

    @Enumerated(EnumType.STRING)
    @Column(name = "audience_mode", nullable = false, length = 20)
    private FormAudienceMode audienceMode = FormAudienceMode.ALL;

    /** Bumped whenever a field is added, changed or (de)activated. Submissions record the version they used. */
    @Column(name = "schema_version", nullable = false)
    private int schemaVersion = 1;

    @Column(name = "allow_multiple_submissions", nullable = false)
    private boolean allowMultipleSubmissions = true;

    @Column(name = "opens_at")
    private Instant opensAt;

    @Column(name = "closes_at")
    private Instant closesAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public CustomForm() {
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    @Override
    public UUID getOrganizationId() { return organizationId; }
    @Override
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public FormPurpose getPurpose() { return purpose; }
    public void setPurpose(FormPurpose purpose) { this.purpose = purpose; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public FormStatus getStatus() { return status; }
    public void setStatus(FormStatus status) { this.status = status; }
    public FormAccessMode getAccessMode() { return accessMode; }
    public void setAccessMode(FormAccessMode accessMode) { this.accessMode = accessMode; }
    public FormAudienceMode getAudienceMode() { return audienceMode; }
    public void setAudienceMode(FormAudienceMode audienceMode) { this.audienceMode = audienceMode; }
    public int getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(int schemaVersion) { this.schemaVersion = schemaVersion; }
    public boolean isAllowMultipleSubmissions() { return allowMultipleSubmissions; }
    public void setAllowMultipleSubmissions(boolean allowMultipleSubmissions) { this.allowMultipleSubmissions = allowMultipleSubmissions; }
    public Instant getOpensAt() { return opensAt; }
    public void setOpensAt(Instant opensAt) { this.opensAt = opensAt; }
    public Instant getClosesAt() { return closesAt; }
    public void setClosesAt(Instant closesAt) { this.closesAt = closesAt; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
