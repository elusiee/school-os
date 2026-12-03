package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardService;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.dto.RcDtos;
import com.empuci.school_mgt_system.modules.reportcarddesigner.validation.ReportCardConfigValidator;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReportCardRenderServiceTest {
    private static final UUID ORG = UUID.randomUUID();
    private static final UUID STUDENT = UUID.randomUUID();
    private static final UUID TERM = UUID.randomUUID();
    private static final UUID SECTION = UUID.randomUUID();

    @Mock private ReportCardService reportCards;
    @Mock private ReportCardTemplateService templates;
    @Mock private ReportCardAssessmentService assessments;
    @Mock private ReportCardCustomSectionService customSections;
    @Mock private TermResultRepository termResults;
    @Mock private GradeScaleRepository gradeScales;
    @Mock private StudentProfileRepository students;
    @Mock private OrganizationRepository organizations;
    @Mock private OrganizationBrandingRepository organizationBranding;

    private ReportCardRenderService service;
    private ReportCardConfigValidator validator;

    @BeforeEach
    void setUp() {
        service = new ReportCardRenderService(reportCards, templates, assessments, customSections,
                termResults, gradeScales, students, organizations, organizationBranding);
        validator = new ReportCardConfigValidator();
        when(reportCards.loadReportCard(STUDENT, TERM)).thenReturn(base());
        when(termResults.findByClassSectionIdAndTermIdOrderByAverageScoreDesc(SECTION, TERM)).thenReturn(List.of());
        when(students.findById(STUDENT)).thenReturn(Optional.of(StudentProfile.builder().id(STUDENT).build()));
        when(gradeScales.findByOrganizationId(ORG)).thenReturn(List.of(gradeScale()));
        when(assessments.assessmentSections(ORG, STUDENT, TERM)).thenReturn(List.of());
        when(customSections.sections(ORG)).thenReturn(List.of());
        when(customSections.valuesForStudent(ORG, STUDENT, TERM)).thenReturn(List.of());
        when(organizations.findById(ORG)).thenReturn(Optional.empty());
        when(organizationBranding.findById(ORG)).thenReturn(Optional.empty());
    }

    @Test
    void draftResultUsesAssignedTemplateConfig() {
        TermResult result = TermResult.builder().build();
        when(termResults.findByStudentProfileIdAndTermId(STUDENT, TERM)).thenReturn(Optional.of(result));
        Map<String, Object> config = validator.validate(Map.of("primaryColor", "#123456"));
        when(templates.resolve(any(), any(), any(), any())).thenReturn(new RcDtos.TemplateResolution(
                UUID.randomUUID(), UUID.randomUUID(), "Assigned", 2, config));

        RcDtos.RenderData data = service.render(ORG, STUDENT, TERM);
        assertFalse(data.historical());
        assertEquals("#123456", data.config().get("primaryColor"));
        assertEquals(2, data.template().get("versionNumber"));
        assertEquals(1, data.gradingLegend().size());
        assertEquals("A", data.gradingLegend().get(0).get("grade"));
        verify(templates).resolve(any(), any(), any(), any());
    }

    @Test
    void finalizedResultRendersFromImmutableTemplateSnapshot() {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("templateId", UUID.randomUUID().toString());
        snapshot.put("templateName", "Issued template");
        snapshot.put("versionNumber", 1);
        snapshot.put("config", validator.validate(Map.of("primaryColor", "#ABCDEF")));
        TermResult result = TermResult.builder().status(TermResultStatus.FINALIZED).templateSnapshot(snapshot).build();
        when(termResults.findByStudentProfileIdAndTermId(STUDENT, TERM)).thenReturn(Optional.of(result));

        RcDtos.RenderData data = service.render(ORG, STUDENT, TERM);
        assertTrue(data.historical());
        assertEquals("#ABCDEF", data.config().get("primaryColor"));
        assertEquals("Issued template", data.template().get("name"));
        verify(templates, never()).resolve(any(), any(), any(), any());
    }

    @Test
    void finalizedResultUsesSnapshotAssessmentCustomDataAndOrganizationBranding() {
        UUID logoId = UUID.randomUUID();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("templateId", UUID.randomUUID().toString());
        snapshot.put("templateName", "Issued template");
        snapshot.put("versionNumber", 3);
        snapshot.put("config", validator.validate(Map.of()));
        snapshot.put("assessments", List.of(Map.of("id", "snapshot-category", "name", "Snapshot assessment", "traits", List.of())));
        snapshot.put("customSections", List.of(Map.of("id", UUID.randomUUID().toString(), "name", "Snapshot section",
                "scopeType", "STUDENT", "fields", List.of(), "sequence", 1, "active", true)));
        snapshot.put("customValues", List.of(Map.of("id", UUID.randomUUID().toString(), "sectionId", UUID.randomUUID().toString(),
                "scopeType", "STUDENT", "values", Map.of("comment", "Captured"))));
        snapshot.put("staticValues", Map.of("section", Map.of("tagline", "Captured")));
        snapshot.put("brandingConfig", Map.of("school", Map.of("name", "Historic School", "motto", "Always learn")));
        snapshot.put("organizationIdentity", Map.of("name", "Historic School", "address", "Old address"));
        snapshot.put("schoolLogoAssetId", logoId.toString());
        snapshot.put("schoolStampAssetId", null);
        when(termResults.findByStudentProfileIdAndTermId(STUDENT, TERM)).thenReturn(Optional.of(
                TermResult.builder().status(TermResultStatus.FINALIZED).templateSnapshot(snapshot).build()));

        RcDtos.RenderData data = service.render(ORG, STUDENT, TERM);

        assertTrue(data.historical());
        assertEquals("snapshot-category", data.assessments().get(0).get("id"));
        assertEquals("Snapshot section", data.customSections().get(0).name());
        assertEquals("Captured", data.customValues().get(0).values().get("comment"));
        assertEquals("Captured", ((Map<?, ?>) data.staticValues().get("section")).get("tagline"));
        assertEquals("Historic School", ((Map<?, ?>) data.brandingConfig().get("school")).get("name"));
        assertEquals("Old address", data.organizationIdentity().get("address"));
        assertEquals(logoId, data.schoolLogoAssetId());
        verifyNoInteractions(assessments, customSections);
    }

    @Test
    void academicFiguresRemainTheOnesReturnedByTheAuthoritativeService() {
        when(termResults.findByStudentProfileIdAndTermId(STUDENT, TERM)).thenReturn(Optional.of(TermResult.builder().build()));
        when(templates.resolve(any(), any(), any(), any())).thenReturn(new RcDtos.TemplateResolution(
                UUID.randomUUID(), UUID.randomUUID(), "Template", 1, validator.validate(Map.of())));
        RcDtos.RenderData data = service.render(ORG, STUDENT, TERM);
        assertEquals(new BigDecimal("75.00"), data.base().averageScore());
        assertEquals(1, data.base().subjects().size());
    }

    @Test
    void finalizedResultFallsBackToLivePrincipalNameWhenSnapshotBrandingPrincipalIsEmpty() {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("templateId", UUID.randomUUID().toString());
        snapshot.put("templateName", "Issued template");
        snapshot.put("versionNumber", 1);
        snapshot.put("config", validator.validate(Map.of()));
        snapshot.put("brandingConfig", Map.of("principalName", ""));
        when(termResults.findByStudentProfileIdAndTermId(STUDENT, TERM)).thenReturn(Optional.of(
                TermResult.builder().status(TermResultStatus.FINALIZED).templateSnapshot(snapshot).build()));
        when(organizations.findById(ORG)).thenReturn(Optional.of(
                com.empuci.school_mgt_system.modules.organization.entity.Organization.builder()
                        .id(ORG).name("Test School")
                        .brandingConfig(Map.of("principalName", "Dr. Adaobi Nwosu")).build()));

        RcDtos.RenderData data = service.render(ORG, STUDENT, TERM);
        assertEquals("Dr. Adaobi Nwosu", data.brandingConfig().get("principalName"));
    }

    private ReportCardResponse base() {
        return new ReportCardResponse(UUID.randomUUID(),
                new ReportCardResponse.TermSummary(TERM, "First Term"),
                new ReportCardResponse.ClassSectionSummary(SECTION, "JSS 1", "A"),
                new ReportCardResponse.AcademicSessionSummary(UUID.randomUUID(), "2026/2027"),
                new ReportCardResponse.StudentSummary(STUDENT, "Ada", "Okafor", "AD/1"),
                new ReportCardResponse.OrganizationSummary(ORG, "Test School"),
                "Ada Okafor", "AD/1", new BigDecimal("750.00"), new BigDecimal("75.00"), null, null, 1,
                TermResultStatus.DRAFT,
                List.of(new com.empuci.school_mgt_system.modules.grading.dto.SubjectResult(
                        "Mathematics", List.of(), new BigDecimal("75.00"), "B")),
                Map.of(), Map.of(), null, null, null, 0, 0, 0, 0, null, null);
    }

    private GradeScale gradeScale() {
        GradeScale scale = new GradeScale();
        scale.setGradeLabel("A");
        scale.setName("Excellent");
        scale.setMinScore(new BigDecimal("70"));
        scale.setMaxScore(new BigDecimal("100"));
        scale.setRemark("Excellent");
        return scale;
    }
}
