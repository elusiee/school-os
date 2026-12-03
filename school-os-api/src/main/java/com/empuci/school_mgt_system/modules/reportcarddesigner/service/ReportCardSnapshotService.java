package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Captures the presentation inputs used for a finalized report card. */
@Service
@RequiredArgsConstructor
public class ReportCardSnapshotService {
    private final ReportCardTemplateService templates;
    private final ReportCardAssessmentService assessments;
    private final ReportCardCustomSectionService customSections;
    private final OrganizationRepository organizations;
    private final OrganizationBrandingRepository organizationBranding;

    @Transactional
    public void capture(TermResult result) {
        if (result.getTemplateSnapshot() != null) return;
        if (result.getStudentProfile() == null || result.getStudentProfile().getOrganization() == null) return;

        UUID organizationId = result.getStudentProfile().getOrganization().getId();
        UUID studentId = result.getStudentProfile().getId();
        UUID termId = result.getTerm().getId();
        ClassSection section = result.getClassSection();
        UUID branchId = section == null || section.getBranch() == null ? null : section.getBranch().getId();
        UUID classId = section == null || section.getClasses() == null ? null : section.getClasses().getId();
        UUID sectionId = section == null ? null : section.getId();
        RcDtos.TemplateResolution resolution = templates.resolve(organizationId, branchId, classId, sectionId);
        Map<String, Object> config = resolution.config();

        Set<String> selectedCategories = stringSet(config.get("traitCategories"));
        List<Map<String, Object>> assessmentData = assessments.assessmentSections(organizationId, studentId, termId)
                .stream()
                .filter(row -> selectedCategories.isEmpty() || selectedCategories.contains(String.valueOf(row.get("id"))))
                .toList();

        Set<String> selectedCustomIds = stringSet(config.get("customSections"));
        List<RcDtos.CustomSection> selectedSections = customSections.sections(organizationId).stream()
                .filter(definition -> selectedCustomIds.contains(definition.id().toString())).toList();
        Set<UUID> sectionIds = new HashSet<>();
        selectedSections.forEach(definition -> sectionIds.add(definition.id()));
        List<Map<String, Object>> customValueData = customSections.valuesForStudent(organizationId, studentId, termId).stream()
                .filter(value -> sectionIds.contains(value.sectionId())).map(this::customValueMap).toList();
        Map<String, Object> staticValues = new LinkedHashMap<>();
        customSections.valuesForTemplate(organizationId, resolution.versionId()).forEach((key, value) -> {
            try {
                if (sectionIds.contains(UUID.fromString(key))) staticValues.put(key, value);
            } catch (IllegalArgumentException ignored) {
                // Ignore invalid section keys in static-value storage; they cannot be rendered.
            }
        });

        Organization organization = organizations.findById(organizationId).orElse(null);
        OrganizationBranding branding = organizationBranding.findById(organizationId).orElse(null);
        Map<String, Object> brandingConfig = organization == null || organization.getBrandingConfig() == null
                ? Map.of() : new LinkedHashMap<>(organization.getBrandingConfig());
        Map<String, Object> identity = new LinkedHashMap<>();
        if (organization != null) {
            identity.put("name", organization.getName());
            identity.put("address", organization.getAddress());
            identity.put("phone", organization.getPhone());
            identity.put("email", organization.getEmail());
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("templateId", resolution.templateId().toString());
        snapshot.put("templateName", resolution.templateName());
        snapshot.put("versionNumber", resolution.versionNumber());
        snapshot.put("config", config);
        snapshot.put("assessments", assessmentData);
        snapshot.put("customSections", selectedSections.stream().map(this::customSectionMap).toList());
        snapshot.put("customValues", customValueData);
        snapshot.put("staticValues", staticValues);
        snapshot.put("brandingConfig", brandingConfig);
        snapshot.put("organizationIdentity", identity);
        snapshot.put("schoolLogoAssetId", branding == null ? null : stringId(branding.getLogoAssetId()));
        snapshot.put("schoolStampAssetId", branding == null ? null : stringId(branding.getStampAssetId()));
        result.setTemplateSnapshot(snapshot);
        result.setTemplateVersionId(resolution.versionId());
    }

    private Map<String, Object> customSectionMap(RcDtos.CustomSection section) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", stringId(section.id()));
        row.put("name", section.name());
        row.put("heading", section.heading());
        row.put("description", section.description());
        row.put("scopeType", section.scopeType());
        row.put("fields", section.fields());
        row.put("sequence", section.sequence());
        row.put("active", section.active());
        return row;
    }

    private Map<String, Object> customValueMap(RcDtos.CustomValue value) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", stringId(value.id()));
        row.put("sectionId", stringId(value.sectionId()));
        row.put("sectionName", value.sectionName());
        row.put("scopeType", value.scopeType());
        row.put("termId", stringId(value.termId()));
        row.put("studentProfileId", stringId(value.studentProfileId()));
        row.put("values", value.values());
        row.put("updatedAt", value.updatedAt() == null ? null : value.updatedAt().toString());
        return row;
    }

    private Set<String> stringSet(Object value) {
        if (!(value instanceof Collection<?> values)) return Set.of();
        Set<String> result = new HashSet<>();
        values.forEach(item -> result.add(String.valueOf(item)));
        return result;
    }

    private String stringId(UUID id) {
        return id == null ? null : id.toString();
    }
}
