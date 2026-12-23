package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperBlueprintRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperPoolRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperSectionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentNavigationMode;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperConfig;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperBuildMode;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSelectionStrategy;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankVersion;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import com.empuci.school_mgt_system.modules.academic.questionbank.service.QuestionBankService;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentPaperServiceTest {

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ScheduleAccessService scheduleAccess;
    @Mock private AssessmentAccessService accessControl;
    @Mock private AssessmentVersionRepository versionRepository;
    @Mock private AssessmentPaperConfigRepository configRepository;
    @Mock private AssessmentPaperSectionRepository sectionRepository;
    @Mock private AssessmentPaperPoolRepository poolRepository;
    @Mock private AssessmentPaperPoolQuestionRepository poolQuestionRepository;
    @Mock private AssessmentPaperTemplateRepository templateRepository;
    @Mock private AssessmentPaperSnapshotRepository snapshotRepository;
    @Mock private AssessmentPaperSnapshotQuestionRepository snapshotQuestionRepository;
    @Mock private AssessmentCandidatePaperRepository candidatePaperRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private AssessmentSessionRepository sessionRepository;
    @Mock private ClassesRepository classesRepository;
    @Mock private QuestionBankService questionBankService;
    @Mock private AuthorizationService authorizationService;
    @Mock private SecurityContextHelper securityContextHelper;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private EntityManager entityManager;

    @InjectMocks private AssessmentPaperService service;

    private final UUID assessmentId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID subjectId = UUID.randomUUID();
    private final UUID questionId = UUID.randomUUID();
    private Assessment assessment;
    private AssessmentVersion version;
    private QuestionBankVersion question;

    @BeforeEach
    void setUp() {
        Organization organization = Organization.builder().id(organizationId)
                .name("Example School").slug("example").build();
        Branch branch = Branch.builder().id(branchId).name("Main").organization(organization).build();
        assessment = Assessment.builder().id(assessmentId).organization(organization).branch(branch)
                .name("Final Examination").assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20)).endDate(LocalDate.of(2026, 11, 25)).build();
        version = AssessmentVersion.builder().id(versionId).assessment(assessment).versionNumber(1).build();
        question = new QuestionBankVersion();
        question.setId(questionId);
        question.setOrganizationId(organizationId);
        question.setSubjectId(subjectId);
        question.setQuestionType(QuestionType.SINGLE_CHOICE);
        question.setMaxMarks(new BigDecimal("5.00"));
        question.setPromptJson("{\"blocks\":[]}");
        question.setOptionsJson("[]");
        question.setAnswerKeyJson("{\"correctOptionId\":\"a\"}");
        question.setMarkingRulesJson("{}");

        when(scheduleAccess.branchId()).thenReturn(branchId);
        when(scheduleAccess.organizationId()).thenReturn(organizationId);
        when(assessmentRepository.findByIdAndBranchId(assessmentId, branchId))
                .thenReturn(Optional.of(assessment));
        when(versionRepository.findByIdAndAssessmentId(versionId, assessmentId))
                .thenReturn(Optional.of(version));
    }

    @Test
    void copyingADraftPreservesNavigationAndAttemptPolicy() {
        AssessmentPaperConfig source = new AssessmentPaperConfig();
        source.setVersionId(versionId);
        source.setOrganizationId(organizationId);
        source.setBuildMode(AssessmentPaperBuildMode.MANUAL);
        source.setInstructions("Use the source instructions.");
        source.setDurationMinutes(90);
        source.setMaxAttempts(3);
        source.setNavigationMode(AssessmentNavigationMode.SEQUENTIAL);
        source.setTotalMarks(new BigDecimal("25.00"));
        when(configRepository.findByVersionId(versionId)).thenReturn(Optional.of(source));
        AtomicReference<AssessmentPaperConfig> copied = new AtomicReference<>();
        when(configRepository.save(any(AssessmentPaperConfig.class))).thenAnswer(invocation -> {
            AssessmentPaperConfig value = invocation.getArgument(0);
            copied.set(value);
            return value;
        });
        UUID targetVersionId = UUID.randomUUID();
        when(sectionRepository.findByVersionIdOrderBySectionOrder(versionId))
                .thenReturn(List.of());

        service.copyDraft(versionId, targetVersionId, organizationId);

        assertThat(copied.get()).isNotNull();
        assertThat(copied.get().getNavigationMode()).isEqualTo(AssessmentNavigationMode.SEQUENTIAL);
        assertThat(copied.get().getMaxAttempts()).isEqualTo(3);
        assertThat(copied.get().getDurationMinutes()).isEqualTo(90);
        assertThat(copied.get().getVersionId()).isEqualTo(targetVersionId);
    }

    @Test
    void fixedPaperValidationTotalsQuestionMarks() {
        when(questionBankService.requireApprovedVersionForAssessment(questionId, subjectId, null))
                .thenReturn(question);

        var result = service.validate(assessmentId, versionId, request(
                AssessmentPaperBuildMode.MANUAL, BigDecimal.valueOf(5),
                fixedPool(List.of(questionId), 1)));

        assertThat(result.valid()).isTrue();
        assertThat(result.calculatedTotalMarks()).isEqualByComparingTo("5.00");
    }

    @Test
    void blueprintValidationRejectsUnequalCandidateMarks() {
        QuestionBankVersion alternate = new QuestionBankVersion();
        alternate.setId(UUID.randomUUID());
        alternate.setOrganizationId(organizationId);
        alternate.setSubjectId(subjectId);
        alternate.setQuestionType(QuestionType.SINGLE_CHOICE);
        alternate.setMaxMarks(new BigDecimal("3.00"));
        when(questionBankService.findApprovedVersionsForAssessment(
                eq(subjectId), isNull(), anyList(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(List.of(question, alternate));

        AssessmentPaperPoolRequest pool = new AssessmentPaperPoolRequest(
                "Randomized", 1, AssessmentPaperSelectionStrategy.BLUEPRINT, 1,
                new AssessmentPaperBlueprintRequest(null, List.of(), null, null, null, null),
                List.of(), false, false);
        var result = service.validate(assessmentId, versionId,
                request(AssessmentPaperBuildMode.BLUEPRINT, BigDecimal.valueOf(5), pool));

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("BLUEPRINT_MARKS_NOT_EQUIVALENT");
    }

    @Test
    void paperSectionCannotTargetAClassOutsideTheAssessment() {
        UUID foreignClassId = UUID.randomUUID();
        when(questionBankService.requireApprovedVersionForAssessment(questionId, subjectId, foreignClassId))
                .thenReturn(question);

        AssessmentPaperSectionRequest section = new AssessmentPaperSectionRequest(
                subjectId, foreignClassId, "Section A", "", null, 1, null,
                List.of(fixedPool(List.of(questionId), 1)));
        var result = service.validate(assessmentId, versionId,
                new AssessmentPaperRequest(AssessmentPaperBuildMode.MANUAL, null, "", 60,
                        1, com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentNavigationMode.FREE,
                        BigDecimal.valueOf(5), List.of(section)));

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("PAPER_SECTION_CLASS_INVALID");
    }

    private AssessmentPaperPoolRequest fixedPool(List<UUID> questionIds, int count) {
        return new AssessmentPaperPoolRequest("Fixed", 1, AssessmentPaperSelectionStrategy.FIXED,
                count, null, questionIds, false, false);
    }

    private AssessmentPaperRequest request(
            AssessmentPaperBuildMode mode, BigDecimal totalMarks, AssessmentPaperPoolRequest pool) {
        AssessmentPaperSectionRequest section = new AssessmentPaperSectionRequest(
                subjectId, null, "Section A", "", null, 1, null, List.of(pool));
        return new AssessmentPaperRequest(mode, null, "", 60, 1,
                com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentNavigationMode.FREE,
                totalMarks, List.of(section));
    }
}
