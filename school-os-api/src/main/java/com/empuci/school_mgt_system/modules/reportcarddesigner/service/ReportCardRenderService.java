package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardService;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/** Assembles the complete report-card rendering contract from authoritative academic data + template config. */
@Service
@RequiredArgsConstructor
public class ReportCardRenderService {
    private final ReportCardService reportCards;
    private final ReportCardTemplateService templates;
    private final ReportCardAssessmentService assessments;
    private final ReportCardCustomSectionService customSections;
    private final TermResultRepository termResults;
    private final GradeScaleRepository gradeScales;
    private final StudentProfileRepository students;
    private final OrganizationRepository organizations;
    private final OrganizationBrandingRepository organizationBranding;

    @Transactional(readOnly = true)
    public RcDtos.RenderData render(UUID orgId, UUID studentId, UUID termId) {
        // loadReportCard enforces tenant, branch, parent/student and result-scope rules. It is the
        // single authoritative source for academic figures; nothing is recalculated here.
        ReportCardResponse base = reportCards.loadReportCard(studentId, termId);
        ClassSection section = base.classSection() == null ? null
                : termResults.findByStudentProfileIdAndTermId(studentId, termId)
                        .map(TermResult::getClassSection).orElse(null);
        UUID branchId = section == null || section.getBranch() == null ? null : section.getBranch().getId();
        UUID classId = section == null || section.getClasses() == null ? null : section.getClasses().getId();
        UUID sectionId = section == null ? null : section.getId();

        TermResult result = termResults.findByStudentProfileIdAndTermId(studentId, termId).orElse(null);
        boolean historical = result != null && result.getTemplateSnapshot() != null;
        Map<String, Object> snapshot = historical ? result.getTemplateSnapshot() : Map.of();
        RcDtos.TemplateResolution resolution;
        Map<String, Object> templateInfo = new LinkedHashMap<>();
        Map<String, Object> config;
        if (historical) {
            config = map(snapshot.get("config"));
            templateInfo.put("id", snapshot.get("templateId"));
            templateInfo.put("name", snapshot.get("templateName"));
            templateInfo.put("versionNumber", snapshot.get("versionNumber"));
            resolution = null;
        } else {
            resolution = templates.resolve(orgId, branchId, classId, sectionId);
            config = resolution.config();
            templateInfo.put("id", resolution.templateId().toString());
            templateInfo.put("name", resolution.templateName());
            templateInfo.put("versionNumber", resolution.versionNumber());
        }

        List<Map<String, Object>> legend = new ArrayList<>();
        for (GradeScale scale : gradeScales.findByOrganizationId(orgId)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", scale.getId());
            row.put("grade", scale.getGradeLabel());
            row.put("name", scale.getName());
            row.put("min", scale.getMinScore());
            row.put("max", scale.getMaxScore());
            row.put("description", scale.getRemark());
            legend.add(row);
        }
        legend.sort(Comparator.comparing(m -> (java.math.BigDecimal) m.get("min")));

        Set<String> selectedCategories = stringSet(config.get("traitCategories"));
        List<Map<String, Object>> shownAssessments;
        if (snapshot.containsKey("assessments")) {
            shownAssessments = mapList(snapshot.get("assessments"));
        } else {
            shownAssessments = new ArrayList<>();
            for (Map<String, Object> category : assessments.assessmentSections(orgId, studentId, termId)) {
                if (selectedCategories.isEmpty() || selectedCategories.contains(String.valueOf(category.get("id")))) {
                    shownAssessments.add(category);
                }
            }
        }

        List<RcDtos.CustomSection> sectionDefs;
        List<RcDtos.CustomValue> shownValues;
        Map<String, Object> staticValues;
        if (snapshot.containsKey("customSections") && snapshot.containsKey("customValues")
                && snapshot.containsKey("staticValues")) {
            sectionDefs = customSectionList(snapshot.get("customSections"));
            shownValues = customValueList(snapshot.get("customValues"));
            staticValues = map(snapshot.get("staticValues"));
        } else {
            Set<String> selectedCustom = stringSet(config.get("customSections"));
            sectionDefs = customSections.sections(orgId).stream()
                    .filter(s -> selectedCustom.contains(s.id().toString())).toList();
            Set<UUID> allowed = new HashSet<>();
            sectionDefs.forEach(s -> allowed.add(s.id()));
            shownValues = customSections.valuesForStudent(orgId, studentId, termId).stream()
                    .filter(v -> allowed.contains(v.sectionId())).toList();
            staticValues = new LinkedHashMap<>();
            UUID versionId = resolution == null ? null : resolution.versionId();
            if (versionId != null) {
                Map<String, Object> allStatic = customSections.valuesForTemplate(orgId, versionId);
                allStatic.forEach((key, value) -> {
                    try { if (allowed.contains(UUID.fromString(key))) staticValues.put(key, value); }
                    catch (IllegalArgumentException ignored) { }
                });
            }
        }

        UUID photoId = students.findById(studentId).map(StudentProfile::getProfilePhotoAssetId).orElse(null);
        Integer classSize = sectionId == null ? null
                : termResults.findByClassSectionIdAndTermIdOrderByAverageScoreDesc(sectionId, termId).size();

        Organization organization = organizations.findById(orgId).orElse(null);
        OrganizationBranding branding = organizationBranding.findById(orgId).orElse(null);
        Map<String, Object> brandingConfig = snapshot.containsKey("brandingConfig")
                ? new LinkedHashMap<>(map(snapshot.get("brandingConfig")))
                : organization == null || organization.getBrandingConfig() == null
                    ? new LinkedHashMap<>() : new LinkedHashMap<>(organization.getBrandingConfig());
        if (organization != null && organization.getBrandingConfig() != null
                && isBlankText(brandingConfig.get("principalName"))) {
            Object livePrincipal = organization.getBrandingConfig().get("principalName");
            if (!isBlankText(livePrincipal)) {
                brandingConfig.put("principalName", String.valueOf(livePrincipal).trim());
            }
        }
        Map<String, Object> organizationIdentity = snapshot.containsKey("organizationIdentity")
                ? map(snapshot.get("organizationIdentity")) : organizationIdentity(organization);
        UUID schoolLogoAssetId = snapshot.containsKey("schoolLogoAssetId")
                ? uuid(snapshot.get("schoolLogoAssetId")) : branding == null ? null : branding.getLogoAssetId();
        UUID schoolStampAssetId = snapshot.containsKey("schoolStampAssetId")
                ? uuid(snapshot.get("schoolStampAssetId"))
                : result != null && result.getSignatorySnapshot() != null
                    ? uuid(result.getSignatorySnapshot().get("schoolStampAssetId"))
                    : branding == null ? null : branding.getStampAssetId();

        return new RcDtos.RenderData(base, templateInfo, config, legend, shownAssessments,
                sectionDefs, shownValues, staticValues, brandingConfig, organizationIdentity,
                photoId, schoolLogoAssetId, schoolStampAssetId, classSize, historical);
    }

    private Map<String, Object> organizationIdentity(Organization organization) {
        if (organization == null) return Map.of();
        Map<String, Object> identity = new LinkedHashMap<>();
        identity.put("name", organization.getName());
        identity.put("address", organization.getAddress());
        identity.put("phone", organization.getPhone());
        identity.put("email", organization.getEmail());
        return identity;
    }

    private Map<String, Object> map(Object value) {
        if (!(value instanceof Map<?, ?> source)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }

    private List<Map<String, Object>> mapList(Object value) {
        if (!(value instanceof List<?> source)) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : source) {
            Map<String, Object> row = map(item);
            if (!row.isEmpty()) result.add(row);
        }
        return result;
    }

    private List<RcDtos.CustomSection> customSectionList(Object value) {
        List<RcDtos.CustomSection> result = new ArrayList<>();
        for (Map<String, Object> row : mapList(value)) {
            result.add(new RcDtos.CustomSection(uuid(row.get("id")), string(row.get("name")),
                    string(row.get("heading")), string(row.get("description")), string(row.get("scopeType")),
                    mapList(row.get("fields")), integer(row.get("sequence")), Boolean.TRUE.equals(row.get("active"))));
        }
        return result;
    }

    private List<RcDtos.CustomValue> customValueList(Object value) {
        List<RcDtos.CustomValue> result = new ArrayList<>();
        for (Map<String, Object> row : mapList(value)) {
            Object updated = row.get("updatedAt");
            Instant updatedAt = updated instanceof Instant instant ? instant
                    : updated instanceof String text ? Instant.parse(text) : null;
            result.add(new RcDtos.CustomValue(uuid(row.get("id")), uuid(row.get("sectionId")),
                    string(row.get("sectionName")), string(row.get("scopeType")), uuid(row.get("termId")),
                    uuid(row.get("studentProfileId")), map(row.get("values")), updatedAt));
        }
        return result;
    }

    private UUID uuid(Object value) {
        if (value instanceof UUID id) return id;
        if (value instanceof String text && !text.isBlank()) return UUID.fromString(text);
        return null;
    }

    private String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private boolean isBlankText(Object value) {
        return !(value instanceof String text) || text.isBlank();
    }

    private int integer(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private Set<String> stringSet(Object value) {
        Set<String> out = new HashSet<>();
        if (value instanceof List<?> list) {
            list.forEach(v -> out.add(String.valueOf(v)));
        }
        return out;
    }
}
