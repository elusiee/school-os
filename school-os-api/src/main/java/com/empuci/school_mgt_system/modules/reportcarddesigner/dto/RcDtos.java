package com.empuci.school_mgt_system.modules.reportcarddesigner.dto;

import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Request and response contracts for the report-card designer. Entities are never returned directly. */
public final class RcDtos {
    private RcDtos() {}

    public record TemplateSummary(
            UUID id, String name, String description, String builtInKey, String baseKey, boolean active,
            int draftVersionNumber, int activeVersionNumber, Instant createdAt, Instant updatedAt) {}

    public record VersionSummary(UUID id, int versionNumber, String status, Instant publishedAt) {}

    public record TemplateDetail(TemplateSummary template, List<VersionSummary> versions, Map<String, Object> config) {}

    public record Assignment(
            UUID id, String scopeType, UUID branchId, UUID classId, UUID classSectionId,
            UUID templateId, String templateName, int priority, boolean active) {}

    public record TemplateResolution(UUID templateId, UUID versionId, String templateName,
                                     int versionNumber, Map<String, Object> config) {}

    /** Complete, backend-authoritative rendering contract for one student/term report card. */
    public record RenderData(
            ReportCardResponse base,
            Map<String, Object> template,
            Map<String, Object> config,
            List<Map<String, Object>> gradingLegend,
            List<Map<String, Object>> assessments,
            List<CustomSection> customSections,
            List<CustomValue> customValues,
            Map<String, Object> staticValues,
            Map<String, Object> brandingConfig,
            Map<String, Object> organizationIdentity,
            UUID studentPhotoAssetId,
            UUID schoolLogoAssetId,
            UUID schoolStampAssetId,
            Integer classSize,
            boolean historical) {}

    public record Trait(UUID id, UUID categoryId, String name, int sequence, boolean active, List<String> applicableLevels) {}

    public record TraitCategory(
            UUID id, String name, String kind, String description, int sequence, boolean active, List<Trait> traits) {}

    public record RatingScale(
            UUID id, String name, String description, String kind, int versionNumber,
            List<Map<String, Object>> values, boolean active) {}

    public record TraitScore(
            UUID traitId, String traitName, String categoryKind, UUID scaleId, String ratingValue,
            String ratingLabel, String remark) {}

    public record CustomSection(
            UUID id, String name, String heading, String description, String scopeType,
            List<Map<String, Object>> fields, int sequence, boolean active) {}

    public record CustomValue(
            UUID id, UUID sectionId, String sectionName, String scopeType, UUID termId,
            UUID studentProfileId, Map<String, Object> values, Instant updatedAt) {}

    public record TemplateCreate(String name, String description, String baseKey) {}

    public record ConfigUpdate(Map<String, Object> config, boolean publish) {}

    public record AssignmentRequest(
            String scopeType, UUID branchId, UUID classId, UUID classSectionId, UUID templateId,
            int priority, boolean active) {}

    public record CategoryRequest(String name, String kind, String description, int sequence, boolean active) {}

    public record TraitRequest(String name, int sequence, List<String> applicableLevels, boolean active) {}

    public record ScaleRequest(
            String name, String description, String kind, List<Map<String, Object>> values, boolean active) {}

    public record ScoreEntry(UUID traitId, UUID scaleId, String ratingValue, String remark) {}

    public record TraitScoresRequest(List<ScoreEntry> scores) {}

    public record CustomSectionRequest(
            String name, String heading, String description, String scopeType,
            List<Map<String, Object>> fields, int sequence, boolean active) {}

    public record CustomValueRequest(
            String scopeType, UUID termId, UUID studentProfileId, Map<String, Object> values) {}

    public record StaticValueRequest(UUID templateVersionId, Map<String, Object> values) {}
}
