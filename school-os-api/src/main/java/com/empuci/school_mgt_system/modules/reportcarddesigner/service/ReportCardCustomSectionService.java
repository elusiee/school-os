package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcCustomSection;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcCustomValue;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcRatingScale;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcCustomSectionRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcCustomValueRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcRatingScaleRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.RcTemplateVersionRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;

/** Custom section definitions and their scoped values. Definitions never hold student data. */
@Service
@RequiredArgsConstructor
public class ReportCardCustomSectionService {
    private static final List<String> FIELD_TYPES = List.of(
            "SHORT_TEXT", "LONG_TEXT", "NUMBER", "RATING", "SELECT", "DATE", "CHECKBOX", "TABLE", "RICH_TEXT");

    private final RcCustomSectionRepository sections;
    private final RcCustomValueRepository values;
    private final RcRatingScaleRepository scales;
    private final RcTemplateVersionRepository templateVersions;
    private final ReportCardDataEntryGuard entryGuard;
    private final UserRepository users;
    private final AuditService audit;
    private final AuthorizationService authorization;
    private final SecurityContextHelper security;

    @Transactional(readOnly = true)
    public List<RcDtos.CustomSection> sections(UUID orgId) {
        return sections.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(orgId)
                .stream().map(this::section).toList();
    }

    @Transactional(readOnly = true)
    public RcDtos.CustomSection get(UUID orgId, UUID id) {
        return section(owned(orgId, id));
    }

    @Transactional
    public RcDtos.CustomSection create(UUID orgId, UUID userId, RcDtos.CustomSectionRequest request) {
        RcCustomSection section = RcCustomSection.builder()
                .organizationId(orgId)
                .name(plain(request.name(), 120, "name"))
                .heading(request.heading() == null ? null : plain(request.heading(), 160, "heading"))
                .description(request.description() == null ? null : plain(request.description(), 500, "description"))
                .scopeType(scope(request.scopeType()))
                .fields(validateFields(orgId, request.fields()))
                .sequence(request.sequence())
                .active(request.active())
                .createdBy(userId)
                .build();
        section = sections.save(section);
        audit(orgId, userId, "REPORT_CARD_CUSTOM_SECTION_CREATED", section.getId(), section.getName());
        return section(section);
    }

    @Transactional
    public RcDtos.CustomSection update(UUID orgId, UUID userId, UUID id, RcDtos.CustomSectionRequest request) {
        RcCustomSection section = owned(orgId, id);
        section.setName(plain(request.name(), 120, "name"));
        section.setHeading(request.heading() == null ? null : plain(request.heading(), 160, "heading"));
        section.setDescription(request.description() == null ? null : plain(request.description(), 500, "description"));
        section.setScopeType(scope(request.scopeType()));
        section.setFields(validateFields(orgId, request.fields()));
        section.setSequence(request.sequence());
        section.setActive(request.active());
        sections.save(section);
        audit(orgId, userId, "REPORT_CARD_CUSTOM_SECTION_UPDATED", id, section.getName());
        return section(section);
    }

    @Transactional(readOnly = true)
    public List<RcDtos.CustomValue> valuesForStudent(UUID orgId, UUID studentId, UUID termId) {
        Map<UUID, String> names = new HashMap<>();
        sections.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(orgId).forEach(s -> names.put(s.getId(), s.getName()));
        return values.findByOrganizationIdAndStudentProfileIdAndTermId(orgId, studentId, termId).stream()
                .map(v -> value(v, names.get(v.getSectionId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<RcDtos.CustomValue> valuesForTerm(UUID orgId, UUID termId) {
        entryGuard.requireOrganizationWidePermission(orgId, termId, "REPORT_CARD_TEMPLATE_VIEW", "RESULT_VIEW");
        Map<UUID, String> names = new HashMap<>();
        sections.findByOrganizationIdAndActiveTrueOrderBySequenceAscNameAsc(orgId).forEach(s -> names.put(s.getId(), s.getName()));
        return values.findByOrganizationIdAndTermId(orgId, termId).stream()
                .filter(value -> value.getStudentProfileId() == null
                        ? canViewTermValue(orgId)
                        : canViewStudentValue(orgId, value.getStudentProfileId()))
                .map(v -> value(v, names.get(v.getSectionId()))).toList();
    }

    private boolean canViewStudentValue(UUID orgId, UUID studentId) {
        UUID userId = security.getAuthenticatedUserId();
        return userId != null && orgId != null && authorization.hasResourceAccess(
                userId, orgId, BranchContext.getBranchId(), "RESULT_VIEW",
                ResourceType.STUDENT, studentId);
    }

    private boolean canViewTermValue(UUID orgId) {
        UUID userId = security.getAuthenticatedUserId();
        return userId != null && orgId != null && authorization.hasOrganizationPermission(
                userId, orgId, BranchContext.getBranchId(), "RESULT_VIEW");
    }

    @Transactional
    public RcDtos.CustomValue saveValue(UUID orgId, UUID userId, UUID sectionId, RcDtos.CustomValueRequest request) {
        RcCustomSection section = owned(orgId, sectionId);
        String scope = scope(request.scopeType());
        if (!section.getScopeType().equals(scope)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Value scope does not match the section definition.");
        }
        Map<String, Object> checked = validateValues(orgId, section, request.values());
        RcCustomValue current = null;
        if ("STUDENT".equals(scope)) {
            if (request.studentProfileId() == null || request.termId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student and term are required.");
            }
            entryGuard.require(orgId, request.studentProfileId(), request.termId(), "REPORT_CARD_CUSTOM_DATA_ENTRY");
            current = values.findByOrganizationIdAndStudentProfileIdAndTermId(orgId, request.studentProfileId(), request.termId())
                    .stream().filter(v -> v.getSectionId().equals(sectionId)).findFirst().orElse(null);
        } else if ("TERM".equals(scope)) {
            if (request.termId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Term is required.");
            entryGuard.requireOrganizationWidePermission(
                    orgId, request.termId(), "REPORT_CARD_CUSTOM_DATA_ENTRY");
            current = values.findByOrganizationIdAndTermId(orgId, request.termId()).stream()
                    .filter(v -> v.getSectionId().equals(sectionId) && "TERM".equals(v.getScopeType()))
                    .findFirst().orElse(null);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Template-level content is configured on the template version, not here.");
        }
        if (current == null) {
            current = RcCustomValue.builder().organizationId(orgId).sectionId(sectionId).scopeType(scope)
                    .termId(request.termId()).studentProfileId(request.studentProfileId()).build();
        }
        current.setValues(checked);
        current.setUpdatedBy(userId);
        current = values.save(current);
        audit(orgId, userId, "REPORT_CARD_CUSTOM_VALUE_SAVED", current.getId(), section.getName());
        return value(current, section.getName());
    }

    /** Static content is stored against a template version, so changing it cannot alter older versions. */
    @Transactional
    public RcDtos.CustomValue saveStaticValue(UUID orgId, UUID userId, UUID sectionId, RcDtos.StaticValueRequest request) {
        RcCustomSection section = owned(orgId, sectionId);
        if (!"STATIC".equals(section.getScopeType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This section is not configured for template-level content.");
        }
        if (request.templateVersionId() == null
                || templateVersions.findByIdAndOrganizationId(request.templateVersionId(), orgId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Template version not found.");
        }
        Map<String, Object> checked = validateValues(orgId, section, request.values());
        RcCustomValue current = values.findByOrganizationIdAndTemplateVersionId(orgId, request.templateVersionId()).stream()
                .filter(v -> v.getSectionId().equals(sectionId)).findFirst().orElse(null);
        if (current == null) {
            current = RcCustomValue.builder().organizationId(orgId).sectionId(sectionId)
                    .scopeType("STATIC").templateVersionId(request.templateVersionId()).build();
        }
        current.setValues(checked);
        current.setUpdatedBy(userId);
        current = values.save(current);
        audit(orgId, userId, "REPORT_CARD_CUSTOM_VALUE_SAVED", current.getId(), section.getName() + " (static)");
        return value(current, section.getName());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> valuesForTemplate(UUID orgId, UUID templateVersionId) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (RcCustomValue v : values.findByOrganizationIdAndTemplateVersionId(orgId, templateVersionId)) {
            out.put(String.valueOf(v.getSectionId()), v.getValues());
        }
        return out;
    }

    private List<Map<String, Object>> validateFields(UUID orgId, List<Map<String, Object>> fields) {
        if (fields == null || fields.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A custom section needs at least one field.");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        int order = 0;
        for (Map<String, Object> raw : fields) {
            Map<String, Object> f = new LinkedHashMap<>();
            String key = plain(raw.get("key"), 60, "field key").replaceAll("[^A-Za-z0-9_]", "_");
            if (!keys.add(key)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate field key: " + key);
            String type = String.valueOf(raw.getOrDefault("type", "SHORT_TEXT")).trim().toUpperCase(Locale.ROOT);
            if (!FIELD_TYPES.contains(type)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported field type: " + type);
            f.put("key", key);
            f.put("label", plain(raw.get("label"), 120, "field label"));
            f.put("type", type);
            f.put("required", Boolean.parseBoolean(String.valueOf(raw.getOrDefault("required", false))));
            f.put("visible", raw.get("visible") == null || Boolean.parseBoolean(String.valueOf(raw.get("visible"))));
            f.put("order", raw.get("order") == null ? order++ : ((Number) raw.get("order")).intValue());
            if ("SELECT".equals(type)) {
                List<String> options = new ArrayList<>();
                if (raw.get("options") instanceof List<?> list) {
                    for (Object option : list) options.add(plain(option, 100, "option"));
                }
                if (options.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A select field needs options.");
                f.put("options", options);
            }
            if ("RATING".equals(type)) {
                String scaleId = raw.get("scaleId") == null ? null : String.valueOf(raw.get("scaleId"));
                if (scaleId == null || scales.findByIdAndOrganizationId(UUID.fromString(scaleId), orgId).isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rating field needs a valid scale.");
                }
                f.put("scaleId", scaleId);
            }
            if ("TABLE".equals(type)) {
                List<Map<String, Object>> columns = new ArrayList<>();
                if (raw.get("columns") instanceof List<?> list) {
                    for (Object col : list) {
                        Map<String, Object> source = asMap(col);
                        columns.add(Map.of(
                                "key", plain(source.get("key"), 60, "column key"),
                                "label", plain(source.get("label"), 120, "column label"),
                                "type", "SHORT_TEXT"));
                    }
                }
                if (columns.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A table field needs columns.");
                f.put("columns", columns);
            }
            out.add(f);
        }
        out.sort(Comparator.comparingInt(v -> (Integer) v.get("order")));
        return out;
    }

    private Map<String, Object> validateValues(UUID orgId, RcCustomSection section, Map<String, Object> values) {
        if (values == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Values are required.");
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> field : section.getFields()) {
            String key = String.valueOf(field.get("key"));
            Object value = values.get(key);
            if (value == null || String.valueOf(value).isBlank()) {
                if (Boolean.TRUE.equals(field.get("required"))) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Field " + field.get("label") + " is required.");
                }
                continue;
            }
            String type = String.valueOf(field.get("type"));
            switch (type) {
                case "NUMBER" -> {
                    try { Double.parseDouble(String.valueOf(value)); }
                    catch (NumberFormatException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.get("label") + " must be a number."); }
                    out.put(key, value);
                }
                case "DATE" -> {
                    try { LocalDate.parse(String.valueOf(value)); }
                    catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.get("label") + " must be a date."); }
                    out.put(key, value);
                }
                case "CHECKBOX" -> out.put(key, Boolean.parseBoolean(String.valueOf(value)));
                case "SELECT" -> {
                    List<?> options = (List<?>) field.get("options");
                    if (options == null || !options.contains(String.valueOf(value))) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid choice for " + field.get("label") + ".");
                    }
                    out.put(key, plain(value, 100, String.valueOf(field.get("label"))));
                }
                case "RATING" -> {
                    RcRatingScale scale = scales.findByIdAndOrganizationId(UUID.fromString(String.valueOf(field.get("scaleId"))), orgId)
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Rating scale is missing."));
                    String rating = plain(value, 40, String.valueOf(field.get("label")));
                    if (scale.getValues().stream().noneMatch(v -> rating.equalsIgnoreCase(String.valueOf(v.get("value"))))) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid rating for " + field.get("label") + ".");
                    }
                    out.put(key, rating);
                }
                case "TABLE" -> {
                    if (!(value instanceof List<?> rows)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field.get("label") + " must be a table.");
                    List<Map<String, Object>> checkedRows = new ArrayList<>();
                    for (Object row : rows) {
                        Map<String, Object> checkedRow = new LinkedHashMap<>();
                        for (Object col : (List<?>) field.get("columns")) {
                            String colKey = String.valueOf(((Map<?, ?>) col).get("key"));
                            Object cell = asMap(row).get(colKey);
                            if (cell != null) checkedRow.put(colKey, plain(cell, 300, colKey));
                        }
                        checkedRows.add(checkedRow);
                    }
                    out.put(key, checkedRows);
                }
                default -> out.put(key, plain(value, type.equals("LONG_TEXT") || type.equals("RICH_TEXT") ? 4000 : 300,
                        String.valueOf(field.get("label"))));
            }
        }
        return out;
    }

    private RcDtos.CustomSection section(RcCustomSection s) {
        return new RcDtos.CustomSection(s.getId(), s.getName(), s.getHeading(), s.getDescription(),
                s.getScopeType(), s.getFields(), s.getSequence(), s.isActive());
    }

    private RcDtos.CustomValue value(RcCustomValue v, String name) {
        return new RcDtos.CustomValue(v.getId(), v.getSectionId(), name, v.getScopeType(), v.getTermId(),
                v.getStudentProfileId(), v.getValues(), v.getUpdatedAt());
    }

    private RcCustomSection owned(UUID orgId, UUID id) {
        return sections.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Custom section not found."));
    }

    private Map<String, Object> asMap(Object value) {
        if (!(value instanceof Map<?, ?> source)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid object.");
        Map<String, Object> out = new LinkedHashMap<>();
        source.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    private String scope(String value) {
        String v = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!List.of("STATIC", "TERM", "STUDENT").contains(v)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported custom section scope.");
        }
        return v;
    }

    private String plain(Object value, int max, String field) {
        if (value == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required.");
        String text = String.valueOf(value).trim();
        if (text.isEmpty() || text.contains("<") || text.contains(">")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A safe plain-text value is required for " + field + ".");
        }
        if (text.length() > max) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is too long.");
        return text;
    }

    private void audit(UUID orgId, UUID userId, String action, UUID entityId, String details) {
        User actor = userId == null ? null : users.findByOrganizationIdAndId(orgId, userId).orElse(null);
        audit.record(actor, action, "REPORT_CARD_CUSTOM_SECTION", entityId, details);
    }
}
