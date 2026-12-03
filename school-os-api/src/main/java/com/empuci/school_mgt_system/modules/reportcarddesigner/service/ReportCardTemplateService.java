package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.config.BuiltInReportCardTemplates;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTemplate;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTemplateAssignment;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTemplateVersion;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.*;
import com.empuci.school_mgt_system.modules.reportcarddesigner.validation.ReportCardConfigValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ReportCardTemplateService {
    private final RcTemplateRepository templates;
    private final RcTemplateVersionRepository versions;
    private final RcTemplateAssignmentRepository assignments;
    private final UserRepository users;
    private final AuditService audit;
    private final ReportCardConfigValidator validator;
    private final BuiltInReportCardTemplates builtIns;
    private final BranchRepository branches;
    private final ClassesRepository classes;
    private final ClassSectionRepository classSections;

    /** Creates the school's built-in gallery on first use. Idempotent and safe to call on every read. */
    @Transactional
    public void ensureBuiltIns(UUID orgId) {
        for (BuiltInReportCardTemplates.BuiltIn builtIn : builtIns.catalogue()) {
            RcTemplate existing = templates.findByOrganizationIdAndBuiltInKey(orgId, builtIn.key()).orElse(null);
            if (existing != null) continue;
            RcTemplate template = RcTemplate.builder()
                    .organizationId(orgId)
                    .name(builtIn.name())
                    .description(builtIn.description())
                    .builtInKey(builtIn.key())
                    .baseKey(builtIn.baseKey())
                    .active(false)
                    .build();
            template = templates.save(template);
            versions.save(RcTemplateVersion.builder()
                    .organizationId(orgId)
                    .templateId(template.getId())
                    .versionNumber(1)
                    .status("PUBLISHED")
                    .config(builtIns.config(builtIn.key()))
                    .publishedAt(Instant.now())
                    .build());
            template.setActiveVersionNumber(1);
            templates.save(template);
        }
        if (!templates.existsByOrganizationIdAndActiveTrue(orgId)) {
            RcTemplate legacy = templates.findByOrganizationIdAndBuiltInKey(orgId, BuiltInReportCardTemplates.LEGACY)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Default report-card template is missing."));
            legacy.setActive(true);
            templates.save(legacy);
        }
    }

    @Transactional
    public List<RcDtos.TemplateSummary> list(UUID orgId) {
        ensureBuiltIns(orgId);
        return templates.findByOrganizationIdOrderByCreatedAtAsc(orgId).stream().map(this::summary).toList();
    }

    @Transactional(readOnly = true)
    public RcDtos.TemplateDetail get(UUID orgId, UUID templateId) {
        return detail(orgId, owned(orgId, templateId));
    }

    @Transactional
    public RcDtos.TemplateDetail create(UUID orgId, UUID userId, RcDtos.TemplateCreate request) {
        String name = requireName(request.name());
        String baseKey = request.baseKey();
        if (baseKey != null && !baseKey.isBlank()) {
            if (builtIns.catalogue().stream().noneMatch(b -> b.key().equals(baseKey))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown base template.");
            }
        }
        RcTemplate template = RcTemplate.builder()
                .organizationId(orgId)
                .name(name)
                .description(trimToNull(request.description(), 500))
                .baseKey(baseKey == null || baseKey.isBlank() ? null : baseKey)
                .createdBy(userId)
                .updatedBy(userId)
                .build();
        template = templates.save(template);
        Map<String, Object> config = baseKey == null || baseKey.isBlank()
                ? validator.validate(Map.of())
                : builtIns.config(baseKey);
        versions.save(newVersion(orgId, template, 1, config, false, userId));
        template.setDraftVersionNumber(1);
        templates.save(template);
        audit(orgId, userId, "REPORT_CARD_TEMPLATE_CREATED", template.getId(), "Report-card template created");
        return detail(orgId, template);
    }

    @Transactional
    public RcDtos.TemplateDetail duplicate(UUID orgId, UUID userId, UUID sourceId, String newName) {
        RcTemplate source = owned(orgId, sourceId);
        String name = requireName(newName);
        RcTemplate copy = RcTemplate.builder()
                .organizationId(orgId)
                .name(name)
                .description(source.getDescription())
                .baseKey(source.getBuiltInKey() != null ? source.getBuiltInKey() : source.getBaseKey())
                .createdBy(userId)
                .updatedBy(userId)
                .build();
        copy = templates.save(copy);
        Map<String, Object> config = latestConfig(orgId, source);
        versions.save(newVersion(orgId, copy, 1, config, false, userId));
        copy.setDraftVersionNumber(1);
        templates.save(copy);
        audit(orgId, userId, "REPORT_CARD_TEMPLATE_DUPLICATED", copy.getId(), "Duplicated template " + sourceId);
        return detail(orgId, copy);
    }

    @Transactional
    public RcDtos.TemplateDetail updateConfig(UUID orgId, UUID userId, UUID templateId, RcDtos.ConfigUpdate request) {
        RcTemplate template = owned(orgId, templateId);
        if (template.getBuiltInKey() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Built-in templates cannot be edited. Duplicate it first, then customise the copy.");
        }
        Map<String, Object> config;
        try {
            config = validator.validate(request.config());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        int next = template.getDraftVersionNumber() + 1;
        RcTemplateVersion version = newVersion(orgId, template, next, config, request.publish(), userId);
        versions.save(version);
        template.setDraftVersionNumber(next);
        if (request.publish()) publish(orgId, userId, template, version);
        else templates.save(template);
        audit(orgId, userId, "REPORT_CARD_TEMPLATE_UPDATED", templateId,
                (request.publish() ? "Published version " : "Saved draft version ") + next);
        return detail(orgId, template);
    }

    @Transactional
    public RcDtos.TemplateDetail activate(UUID orgId, UUID userId, UUID templateId) {
        RcTemplate template = owned(orgId, templateId);
        RcTemplateVersion draft = versions.findByTemplateIdAndVersionNumberAndOrganizationId(
                template.getId(), template.getDraftVersionNumber(), orgId).orElse(null);
        if (draft != null && !draft.isPublished()) publish(orgId, userId, template, draft);
        templates.findByOrganizationIdOrderByCreatedAtAsc(orgId).forEach(t -> {
            if (t.isActive() && !t.getId().equals(templateId)) {
                t.setActive(false);
                templates.save(t);
            }
        });
        template.setActive(true);
        templates.save(template);
        audit(orgId, userId, "REPORT_CARD_TEMPLATE_ACTIVATED", templateId, "Template activated");
        return detail(orgId, template);
    }

    @Transactional
    public RcDtos.TemplateDetail deactivate(UUID orgId, UUID userId, UUID templateId) {
        RcTemplate template = owned(orgId, templateId);
        template.setActive(false);
        templates.save(template);
        audit(orgId, userId, "REPORT_CARD_TEMPLATE_DEACTIVATED", templateId, "Template deactivated");
        return detail(orgId, template);
    }

    @Transactional
    public RcDtos.TemplateDetail rename(UUID orgId, UUID userId, UUID templateId, String name) {
        RcTemplate template = owned(orgId, templateId);
        if (template.getBuiltInKey() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Built-in templates cannot be renamed.");
        }
        template.setName(requireName(name));
        template.setUpdatedBy(userId);
        templates.save(template);
        return detail(orgId, template);
    }

    @Transactional(readOnly = true)
    public List<RcDtos.VersionSummary> versions(UUID orgId, UUID templateId) {
        RcTemplate template = owned(orgId, templateId);
        return versions.findByTemplateIdAndOrganizationIdOrderByVersionNumberDesc(template.getId(), orgId)
                .stream().map(v -> new RcDtos.VersionSummary(v.getId(), v.getVersionNumber(), v.getStatus(), v.getPublishedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> config(UUID orgId, UUID templateId, Integer versionNumber) {
        RcTemplate template = owned(orgId, templateId);
        RcTemplateVersion version = versionNumber == null
                ? versions.findByTemplateIdAndVersionNumberAndOrganizationId(template.getId(),
                        template.getActiveVersionNumber() > 0 ? template.getActiveVersionNumber() : template.getDraftVersionNumber(), orgId)
                        .orElse(null)
                : versions.findByTemplateIdAndVersionNumberAndOrganizationId(template.getId(), versionNumber, orgId).orElse(null);
        if (version == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Template version not found.");
        return version.getConfig();
    }

    /** Resolves template config for a class, with explicit precedence: section > class > branch > school. */
    @Transactional
    public Map<String, Object> resolveConfig(UUID orgId, UUID branchId, UUID classId, UUID classSectionId) {
        return resolve(orgId, branchId, classId, classSectionId).config();
    }

    /** Resolves the full template identity and configuration used for a class/term. */
    @Transactional
    public RcDtos.TemplateResolution resolve(UUID orgId, UUID branchId, UUID classId, UUID classSectionId) {
        ensureBuiltIns(orgId);
        RcTemplateAssignment assignment = resolveAssignment(orgId, branchId, classId, classSectionId);
        RcTemplate template;
        if (assignment == null) {
            template = templates.findByOrganizationIdAndBuiltInKey(orgId, BuiltInReportCardTemplates.LEGACY)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Default template is missing."));
        } else {
            template = templates.findByIdAndOrganizationId(assignment.getTemplateId(), orgId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Assigned template is missing."));
        }
        int version = template.getActiveVersionNumber() > 0 ? template.getActiveVersionNumber() : template.getDraftVersionNumber();
        if (version <= 0) version = 1;
        RcTemplateVersion resolved = versions.findByTemplateIdAndVersionNumberAndOrganizationId(template.getId(), version, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Template version is missing."));
        return new RcDtos.TemplateResolution(template.getId(), resolved.getId(), template.getName(), version, resolved.getConfig());
    }

    @Transactional(readOnly = true)
    public RcTemplateAssignment resolveAssignment(UUID orgId, UUID branchId, UUID classId, UUID classSectionId) {
        if (classSectionId != null) {
            var a = assignments.findByOrganizationIdAndClassSectionIdAndScopeTypeAndActiveTrue(orgId, classSectionId, "CLASS_SECTION");
            if (a.isPresent()) return a.get();
        }
        if (classId != null) {
            var a = assignments.findByOrganizationIdAndClassIdAndScopeTypeAndActiveTrue(orgId, classId, "CLASS");
            if (a.isPresent()) return a.get();
        }
        if (branchId != null) {
            var a = assignments.findByOrganizationIdAndBranchIdAndScopeTypeAndActiveTrue(orgId, branchId, "BRANCH");
            if (a.isPresent()) return a.get();
        }
        return assignments.findByOrganizationIdAndScopeTypeAndActiveTrue(orgId, "SCHOOL").orElse(null);
    }

    @Transactional
    public RcDtos.Assignment saveAssignment(UUID orgId, UUID userId, RcDtos.AssignmentRequest request) {
        RcTemplate template = owned(orgId, request.templateId());
        String scope = request.scopeType() == null ? "" : request.scopeType().trim().toUpperCase(Locale.ROOT);
        if (!List.of("SCHOOL", "BRANCH", "CLASS", "CLASS_SECTION").contains(scope)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported assignment scope.");
        }
        validateAssignmentTarget(orgId, scope, request);
        RcTemplateAssignment existing = switch (scope) {
            case "SCHOOL" -> assignments.findByOrganizationIdAndScopeTypeAndActiveTrue(orgId, "SCHOOL").orElse(null);
            case "BRANCH" -> request.branchId() == null ? null
                    : assignments.findByOrganizationIdAndBranchIdAndScopeTypeAndActiveTrue(orgId, request.branchId(), "BRANCH").orElse(null);
            case "CLASS" -> request.classId() == null ? null
                    : assignments.findByOrganizationIdAndClassIdAndScopeTypeAndActiveTrue(orgId, request.classId(), "CLASS").orElse(null);
            default -> request.classSectionId() == null ? null
                    : assignments.findByOrganizationIdAndClassSectionIdAndScopeTypeAndActiveTrue(orgId, request.classSectionId(), "CLASS_SECTION").orElse(null);
        };
        RcTemplateAssignment assignment = existing == null ? new RcTemplateAssignment() : existing;
        assignment.setOrganizationId(orgId);
        assignment.setScopeType(scope);
        assignment.setBranchId("BRANCH".equals(scope) ? request.branchId() : null);
        assignment.setClassId("CLASS".equals(scope) ? request.classId() : null);
        assignment.setClassSectionId("CLASS_SECTION".equals(scope) ? request.classSectionId() : null);
        assignment.setTemplateId(template.getId());
        assignment.setPriority(request.priority());
        assignment.setActive(request.active());
        assignments.save(assignment);
        audit(orgId, userId, "REPORT_CARD_TEMPLATE_ASSIGNED", assignment.getId(), scope + " assignment saved");
        return toAssignment(orgId, assignment);
    }

    @Transactional(readOnly = true)
    public List<RcDtos.Assignment> assignments(UUID orgId) {
        return assignments.findByOrganizationIdAndActiveTrue(orgId).stream().map(a -> toAssignment(orgId, a)).toList();
    }

    @Transactional
    public void deleteAssignment(UUID orgId, UUID userId, UUID assignmentId) {
        RcTemplateAssignment assignment = assignments.findByIdAndOrganizationId(assignmentId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assignment not found."));
        assignments.delete(assignment);
        audit(orgId, userId, "REPORT_CARD_TEMPLATE_ASSIGNMENT_REMOVED", assignmentId, "Assignment removed");
    }

    private void validateAssignmentTarget(UUID orgId, String scope, RcDtos.AssignmentRequest request) {
        boolean invalid = switch (scope) {
            case "SCHOOL" -> request.branchId() != null || request.classId() != null || request.classSectionId() != null;
            case "BRANCH" -> request.branchId() == null || request.classId() != null || request.classSectionId() != null;
            case "CLASS" -> request.classId() == null || request.branchId() != null || request.classSectionId() != null;
            case "CLASS_SECTION" -> request.classSectionId() == null || request.branchId() != null || request.classId() != null;
            default -> true;
        };
        if (invalid) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide only the target required by the assignment scope.");

        boolean exists = switch (scope) {
            case "SCHOOL" -> true;
            case "BRANCH" -> branches.findByIdAndOrganizationId(request.branchId(), orgId).isPresent();
            case "CLASS" -> classes.findByIdAndOrganizationId(request.classId(), orgId).isPresent();
            case "CLASS_SECTION" -> classSections.findByIdAndOrganizationId(request.classSectionId(), orgId).isPresent();
            default -> false;
        };
        if (!exists) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Assignment target not found.");
    }

    private RcDtos.Assignment toAssignment(UUID orgId, RcTemplateAssignment a) {
        String name = templates.findByIdAndOrganizationId(a.getTemplateId(), orgId).map(RcTemplate::getName).orElse(null);
        return new RcDtos.Assignment(a.getId(), a.getScopeType(), a.getBranchId(), a.getClassId(),
                a.getClassSectionId(), a.getTemplateId(), name, a.getPriority(), a.isActive());
    }

    private void publish(UUID orgId, UUID userId, RcTemplate template, RcTemplateVersion version) {
        versions.findByTemplateIdAndOrganizationIdOrderByVersionNumberDesc(template.getId(), orgId).stream()
                .filter(RcTemplateVersion::isPublished)
                .forEach(v -> { v.setStatus("ARCHIVED"); versions.save(v); });
        version.setStatus("PUBLISHED");
        version.setPublishedAt(Instant.now());
        version.setPublishedBy(userId);
        versions.save(version);
        template.setActiveVersionNumber(version.getVersionNumber());
        template.setActive(true);
        templates.save(template);
    }

    private RcTemplateVersion newVersion(UUID orgId, RcTemplate template, int number,
                                         Map<String, Object> config, boolean publish, UUID userId) {
        return RcTemplateVersion.builder()
                .organizationId(orgId)
                .templateId(template.getId())
                .versionNumber(number)
                .status(publish ? "PUBLISHED" : "DRAFT")
                .config(config)
                .publishedAt(publish ? Instant.now() : null)
                .publishedBy(publish ? userId : null)
                .build();
    }

    private Map<String, Object> latestConfig(UUID orgId, RcTemplate template) {
        int version = template.getDraftVersionNumber() > 0 ? template.getDraftVersionNumber() : template.getActiveVersionNumber();
        return versions.findByTemplateIdAndVersionNumberAndOrganizationId(template.getId(), version, orgId)
                .map(RcTemplateVersion::getConfig).orElseGet(() -> validator.validate(Map.of()));
    }

    private RcTemplate owned(UUID orgId, UUID templateId) {
        return templates.findByIdAndOrganizationId(templateId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report-card template not found."));
    }

    private RcDtos.TemplateSummary summary(RcTemplate t) {
        return new RcDtos.TemplateSummary(t.getId(), t.getName(), t.getDescription(), t.getBuiltInKey(), t.getBaseKey(),
                t.isActive(), t.getDraftVersionNumber(), t.getActiveVersionNumber(), t.getCreatedAt(), t.getUpdatedAt());
    }

    private RcDtos.TemplateDetail detail(UUID orgId, RcTemplate t) {
        List<RcDtos.VersionSummary> versionSummaries = versions(orgId, t.getId());
        int version = t.getActiveVersionNumber() > 0 ? t.getActiveVersionNumber() : t.getDraftVersionNumber();
        Map<String, Object> config = versions.findByTemplateIdAndVersionNumberAndOrganizationId(t.getId(), version, orgId)
                .map(RcTemplateVersion::getConfig).orElseGet(() -> validator.validate(Map.of()));
        return new RcDtos.TemplateDetail(summary(t), versionSummaries, config);
    }

    private String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Template name is required.");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Template name is too long.");
        }
        return trimmed;
    }

    private String trimToNull(String value, int max) {
        if (value == null || value.isBlank()) return null;
        return value.trim().length() > max ? value.trim().substring(0, max) : value.trim();
    }

    private void audit(UUID orgId, UUID userId, String action, UUID entityId, String details) {
        User actor = userId == null ? null : users.findByOrganizationIdAndId(orgId, userId).orElse(null);
        audit.record(actor, action, "REPORT_CARD_TEMPLATE", entityId, details);
    }
}
