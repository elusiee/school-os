package com.empuci.school_mgt_system.modules.forms.entity;

import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.empuci.school_mgt_system.security.TenantScoped;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** One response to a STANDALONE form. Answers are validated before they get here and never edited afterwards. */
@Entity
@Table(name = "custom_form_submissions")
@EntityListeners(TenantEntityListener.class)
public class CustomFormSubmission implements TenantScoped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "form_id", nullable = false, updatable = false)
    private UUID formId;

    /** The form's schema_version at the moment this was validated. */
    @Column(name = "form_schema_version", nullable = false, updatable = false)
    private int formSchemaVersion;

    @Column(name = "branch_id", updatable = false)
    private UUID branchId;

    @Column(name = "submitted_by", updatable = false)
    private UUID submittedBy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "answers", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> answers = new LinkedHashMap<>();

    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;

    public CustomFormSubmission() {
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    @Override
    public UUID getOrganizationId() { return organizationId; }
    @Override
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getFormId() { return formId; }
    public void setFormId(UUID formId) { this.formId = formId; }
    public int getFormSchemaVersion() { return formSchemaVersion; }
    public void setFormSchemaVersion(int formSchemaVersion) { this.formSchemaVersion = formSchemaVersion; }
    public UUID getBranchId() { return branchId; }
    public void setBranchId(UUID branchId) { this.branchId = branchId; }
    public UUID getSubmittedBy() { return submittedBy; }
    public void setSubmittedBy(UUID submittedBy) { this.submittedBy = submittedBy; }
    public Map<String, Object> getAnswers() { return answers; }
    public void setAnswers(Map<String, Object> answers) { this.answers = answers; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
