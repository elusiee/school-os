package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.config.BuiltInReportCardTemplates;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.*;
import com.empuci.school_mgt_system.modules.reportcarddesigner.repository.*;
import com.empuci.school_mgt_system.modules.reportcarddesigner.validation.ReportCardConfigValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReportCardDesignerServiceTest {
    private static final UUID ORG = UUID.randomUUID();
    private static final UUID USER = UUID.randomUUID();

    @Mock private RcTemplateRepository templates;
    @Mock private RcTemplateVersionRepository versions;
    @Mock private RcTemplateAssignmentRepository assignments;
    @Mock private UserRepository users;
    @Mock private AuditService audit;
    @Mock private BranchRepository branches;
    @Mock private ClassesRepository classes;
    @Mock private ClassSectionRepository classSections;

    private ReportCardConfigValidator validator;
    private BuiltInReportCardTemplates builtIns;
    private ReportCardTemplateService service;
    private final Map<UUID, RcTemplate> store = new HashMap<>();

    @BeforeEach
    void setUp() {
        validator = new ReportCardConfigValidator();
        builtIns = new BuiltInReportCardTemplates(validator);
        service = new ReportCardTemplateService(templates, versions, assignments, users, audit, validator, builtIns,
                branches, classes, classSections);
        store.clear();
        when(templates.save(any())).thenAnswer(inv -> {
            RcTemplate t = inv.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            store.put(t.getId(), t);
            return t;
        });
        when(templates.findByIdAndOrganizationId(any(), eq(ORG)))
                .thenAnswer(inv -> Optional.ofNullable(store.get(inv.getArgument(0))));
        when(templates.findByOrganizationIdOrderByCreatedAtAsc(ORG))
                .thenAnswer(inv -> new ArrayList<>(store.values()));
        when(templates.existsByOrganizationIdAndActiveTrue(ORG)).thenReturn(true);
        when(versions.findByTemplateIdAndVersionNumberAndOrganizationId(any(), anyInt(), eq(ORG)))
                .thenAnswer(inv -> Optional.of(RcTemplateVersion.builder()
                        .organizationId(ORG).templateId(inv.getArgument(0)).versionNumber(inv.getArgument(1))
                        .status("PUBLISHED").config(validator.validate(Map.of())).build()));
        when(versions.findByTemplateIdAndOrganizationIdOrderByVersionNumberDesc(any(), eq(ORG)))
                .thenAnswer(inv -> List.of(RcTemplateVersion.builder().organizationId(ORG)
                        .templateId(inv.getArgument(0)).versionNumber(1).status("DRAFT")
                        .config(validator.validate(Map.of())).build()));
    }

    @Test
    void validatorRejectsHtmlAndArbitraryColours() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(Map.of(
                "footer", Map.of("text", "<script>alert(1)</script>"))));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(Map.of("primaryColor", "expression(alert(1))")));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(Map.of(
                "sections", List.of(Map.of("key", "UNKNOWN_SECTION")))));
    }

    @Test
    void validatorFillsPredictableDefaults() {
        Map<String, Object> config = validator.validate(Map.of());
        assertEquals("A4", config.get("pageSize"));
        assertEquals("PORTRAIT", config.get("orientation"));
        assertEquals("COMFORTABLE", config.get("layoutPreset"));
        assertEquals(ReportCardConfigValidator.SECTION_KEYS.size(), ((List<?>) config.get("sections")).size());
    }

    @Test
    void builtInTemplatesAreConfiguredNotSeparateCodePaths() {
        for (BuiltInReportCardTemplates.BuiltIn b : builtIns.catalogue()) {
            Map<String, Object> config = builtIns.config(b.key());
            assertEquals("A4", config.get("pageSize"));
            assertNotNull(config.get("sections"));
        }
    }

    @Test
    void creatingAndDuplicatingTemplateCreatesEditableDraftVersions() {
        RcDtos.TemplateDetail created = service.create(ORG, USER, new RcDtos.TemplateCreate("My report", "Custom", null));
        assertEquals(1, created.template().draftVersionNumber());
        assertEquals(0, created.template().activeVersionNumber());
        verify(versions).save(any(RcTemplateVersion.class));

        RcDtos.TemplateDetail copy = service.duplicate(ORG, USER, created.template().id(), "My report copy");
        assertEquals("My report copy", copy.template().name());
        assertEquals(1, copy.template().draftVersionNumber());
    }

    @Test
    void publishingCreatesImmutableVersionAndCanBeActivated() {
        RcTemplate template = template(UUID.randomUUID(), "Editable", null);
        store.put(template.getId(), template);
        RcDtos.TemplateDetail result = service.updateConfig(ORG, USER, template.getId(),
                new RcDtos.ConfigUpdate(Map.of("primaryColor", "#123456"), true));
        assertEquals(2, result.template().draftVersionNumber());
        assertEquals(2, result.template().activeVersionNumber());
        assertTrue(result.template().active());
    }

    @Test
    void builtInTemplatesCannotBeEdited() {
        RcTemplate builtIn = template(UUID.randomUUID(), "Modern", "MODERN");
        store.put(builtIn.getId(), builtIn);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.updateConfig(
                ORG, USER, builtIn.getId(), new RcDtos.ConfigUpdate(Map.of("primaryColor", "#123456"), false)));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void tenantIsolationAppliesToTemplateAccess() {
        when(templates.findByIdAndOrganizationId(any(), eq(UUID.randomUUID()))).thenReturn(Optional.empty());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.get(ORG, UUID.randomUUID()));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void assignmentPrecedencePrefersClassSectionOverSchool() {
        RcTemplateAssignment school = assignment("SCHOOL", null, null, null);
        RcTemplateAssignment section = assignment("CLASS_SECTION", null, null, UUID.randomUUID());
        when(assignments.findByOrganizationIdAndClassSectionIdAndScopeTypeAndActiveTrue(ORG, section.getClassSectionId(), "CLASS_SECTION"))
                .thenReturn(Optional.of(section));
        when(assignments.findByOrganizationIdAndScopeTypeAndActiveTrue(ORG, "SCHOOL")).thenReturn(Optional.of(school));
        assertEquals(section.getId(), service.resolveAssignment(ORG, UUID.randomUUID(), UUID.randomUUID(), section.getClassSectionId()).getId());
    }

    @Test
    void assignmentRejectsTargetsOutsideTheOrganization() {
        RcTemplate template = template(UUID.randomUUID(), "Assigned", null);
        store.put(template.getId(), template);
        UUID foreignBranchId = UUID.randomUUID();
        RcDtos.AssignmentRequest request = new RcDtos.AssignmentRequest(
                "BRANCH", foreignBranchId, null, null, template.getId(), 0, true);

        when(branches.findByIdAndOrganizationId(foreignBranchId, ORG)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.saveAssignment(ORG, USER, request));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(assignments, never()).save(any());
    }

    @Test
    void resolvingTemplateConfigUsesAssignedTemplateVersion() {
        RcTemplate template = template(UUID.randomUUID(), "Assigned", null);
        store.put(template.getId(), template);
        RcTemplateAssignment assignment = assignment("SCHOOL", null, null, null);
        assignment.setTemplateId(template.getId());
        when(assignments.findByOrganizationIdAndScopeTypeAndActiveTrue(ORG, "SCHOOL")).thenReturn(Optional.of(assignment));
        assertEquals("#0B1F1C", service.resolveConfig(ORG, null, null, null).get("primaryColor"));
    }

    @Test
    void customSectionValidationRejectsUnsafeFieldDefinitions() {
        ReportCardCustomSectionService custom = new ReportCardCustomSectionService(
                mock(RcCustomSectionRepository.class), mock(RcCustomValueRepository.class),
                mock(RcRatingScaleRepository.class), mock(RcTemplateVersionRepository.class),
                mock(ReportCardDataEntryGuard.class), users, audit,
                mock(com.empuci.school_mgt_system.common.service.AuthorizationService.class),
                mock(com.empuci.school_mgt_system.security.SecurityContextHelper.class));
        RcDtos.CustomSectionRequest request = new RcDtos.CustomSectionRequest(
                "Observations", "Observations", null, "STUDENT",
                List.of(Map.of("key", "note", "label", "<script>note</script>", "type", "LONG_TEXT", "required", true)),
                0, true);
        assertThrows(ResponseStatusException.class, () -> custom.create(ORG, USER, request));
    }

    @Test
    void ratingScaleVersioningNeverMutatesPreviousVersion() {
        RcRatingScaleRepository scales = mock(RcRatingScaleRepository.class);
        RcRatingScale existing = RcRatingScale.builder().id(UUID.randomUUID()).organizationId(ORG)
                .name("Conduct").versionNumber(1).active(true).values(List.of(Map.of("value", "A"))).build();
        when(scales.findByOrganizationIdAndNameOrderByVersionNumberDesc(ORG, "Conduct")).thenReturn(Optional.of(existing));
        when(scales.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ReportCardAssessmentService assessment = new ReportCardAssessmentService(
                mock(RcTraitCategoryRepository.class), mock(RcTraitRepository.class), scales,
                mock(RcTraitScoreRepository.class), mock(ReportCardDataEntryGuard.class), users, audit);
        RcDtos.RatingScale created = assessment.saveScale(ORG, USER, new RcDtos.ScaleRequest(
                "Conduct", null, "DESCRIPTIVE", List.of(Map.of("value", "A", "label", "Excellent")), true));
        assertEquals(2, created.versionNumber());
        assertEquals(1, existing.getVersionNumber());
        verify(scales, never()).delete(any());
    }

    private RcTemplate template(UUID id, String name, String builtInKey) {
        RcTemplate t = RcTemplate.builder().organizationId(ORG).name(name).builtInKey(builtInKey).build();
        t.setId(id);
        t.setDraftVersionNumber(1);
        t.setActiveVersionNumber(builtInKey == null ? 0 : 1);
        return t;
    }

    private RcTemplateAssignment assignment(String scope, UUID classId, UUID branchId, UUID sectionId) {
        return RcTemplateAssignment.builder().organizationId(ORG).scopeType(scope).classId(classId)
                .branchId(branchId).classSectionId(sectionId).templateId(UUID.randomUUID()).active(true).build();
    }
}
