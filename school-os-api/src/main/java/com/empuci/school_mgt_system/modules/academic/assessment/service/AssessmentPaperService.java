package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperBlueprintRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperPoolRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperSectionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperTemplateRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperSnapshotResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperTemplateResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperValidationResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidatePaper;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentNavigationMode;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperBuildMode;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperConfig;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperPool;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperPoolQuestion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSection;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSelectionStrategy;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSnapshot;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperSnapshotQuestion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperTemplate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidatePaperRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperConfigRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperPoolQuestionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperPoolRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperSectionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperSnapshotQuestionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperSnapshotRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperTemplateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankVersion;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import com.empuci.school_mgt_system.modules.academic.questionbank.service.QuestionBankService;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentPaperService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> TEMPLATE_FIELDS = Set.of(
            "headerText", "footerText", "accentColor", "fontFamily");
    private static final int MAX_QUESTIONS_PER_PAPER = 300;

    private final AssessmentRepository assessmentRepository;
    private final ScheduleAccessService scheduleAccess;
    private final AssessmentAccessService accessControl;
    private final AssessmentVersionRepository versionRepository;
    private final AssessmentPaperConfigRepository configRepository;
    private final AssessmentPaperSectionRepository sectionRepository;
    private final AssessmentPaperPoolRepository poolRepository;
    private final AssessmentPaperPoolQuestionRepository poolQuestionRepository;
    private final AssessmentPaperTemplateRepository templateRepository;
    private final AssessmentPaperSnapshotRepository snapshotRepository;
    private final AssessmentPaperSnapshotQuestionRepository snapshotQuestionRepository;
    private final AssessmentCandidatePaperRepository candidatePaperRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentSessionRepository sessionRepository;
    private final ClassesRepository classesRepository;
    private final QuestionBankService questionBankService;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContextHelper;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;

    @Transactional
    public AssessmentPaperResponse save(UUID assessmentId, UUID versionId, AssessmentPaperRequest request) {
        Assessment assessment = loadAssessment(assessmentId, "ASSESSMENT_UPDATE", true);
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_UPDATE");
        AssessmentVersion version = editableVersion(assessmentId, versionId);
        ResolvedPaper resolved = resolve(request, version);
        if (!resolved.validation().valid()) {
            throw new IllegalArgumentException(validationMessage(resolved.validation()));
        }

        List<AssessmentPaperSection> oldSections =
                sectionRepository.findByVersionIdOrderBySectionOrder(versionId);
        List<UUID> oldSectionIds = oldSections.stream().map(AssessmentPaperSection::getId).toList();
        List<AssessmentPaperPool> oldPools = oldSectionIds.isEmpty()
                ? List.of() : poolRepository.findBySectionIdInOrderBySectionIdAscPoolOrderAsc(oldSectionIds);
        List<UUID> oldPoolIds = oldPools.stream().map(AssessmentPaperPool::getId).toList();
        if (!oldPoolIds.isEmpty()) poolQuestionRepository.deleteByPoolIdIn(oldPoolIds);
        if (!oldSectionIds.isEmpty()) poolRepository.deleteBySectionIdIn(oldSectionIds);
        sectionRepository.deleteByVersionId(versionId);
        entityManager.flush();

        AssessmentPaperConfig config = configRepository.findByVersionId(versionId)
                .orElseGet(AssessmentPaperConfig::new);
        config.setVersionId(versionId);
        config.setOrganizationId(assessment.getOrganization().getId());
        config.setTemplateId(request.templateId());
        config.setBuildMode(request.buildMode());
        config.setInstructions(blankToEmpty(request.instructions()));
        config.setDurationMinutes(request.durationMinutes());
        config.setMaxAttempts(effectiveMaxAttempts(request.maxAttempts()));
        config.setNavigationMode(effectiveNavigationMode(request.navigationMode()));
        config.setTotalMarks(request.totalMarks());
        config.setUpdatedAt(OffsetDateTime.now());
        configRepository.save(config);

        for (ResolvedSection section : resolved.sections()) {
            AssessmentPaperSection savedSection = new AssessmentPaperSection();
            savedSection.setVersionId(versionId);
            savedSection.setSubjectId(section.request().subjectId());
            savedSection.setClassId(section.request().classId());
            savedSection.setTitle(section.request().title().trim());
            savedSection.setInstructions(blankToEmpty(section.request().instructions()));
            savedSection.setTimeGuidanceMinutes(section.request().timeGuidanceMinutes());
            savedSection.setSectionOrder(section.request().sectionOrder());
            savedSection.setRequiredAnswerCount(section.request().requiredAnswerCount());
            savedSection = sectionRepository.saveAndFlush(savedSection);
            for (ResolvedPool pool : section.pools()) {
                AssessmentPaperPool savedPool = new AssessmentPaperPool();
                savedPool.setSectionId(savedSection.getId());
                savedPool.setPoolOrder(pool.request().poolOrder());
                savedPool.setLabel(pool.request().label().trim());
                savedPool.setSelectionStrategy(pool.request().selectionStrategy());
                savedPool.setSelectionCount(pool.request().selectionCount());
                savedPool.setCriteriaJson(writeJson(pool.request().blueprint() == null
                        ? objectMapper.createObjectNode() : objectMapper.valueToTree(pool.request().blueprint())));
                savedPool.setShuffleQuestions(pool.request().shuffleQuestions());
                savedPool.setShuffleOptions(pool.request().shuffleOptions());
                savedPool = poolRepository.saveAndFlush(savedPool);
                if (pool.request().selectionStrategy() == AssessmentPaperSelectionStrategy.FIXED) {
                    for (int i = 0; i < pool.questions().size(); i++) {
                        AssessmentPaperPoolQuestion link = new AssessmentPaperPoolQuestion();
                        link.setPoolId(savedPool.getId());
                        link.setQuestionVersionId(pool.questions().get(i).getId());
                        link.setQuestionOrder(i + 1);
                        poolQuestionRepository.save(link);
                    }
                }
            }
        }
        version.setStatus(AssessmentVersionStatus.DRAFT);
        version.setValidatedAt(null);
        versionRepository.save(version);
        AssessmentPaperRequest persisted = toRequest(versionId, config);
        return toResponse(versionId, persisted, withPersistedIds(versionId, resolve(persisted, version)));
    }

    @Transactional(readOnly = true)
    public AssessmentPaperValidationResponse validate(
            UUID assessmentId, UUID versionId, AssessmentPaperRequest request) {
        Assessment assessment = loadAssessment(assessmentId, "ASSESSMENT_UPDATE", false);
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_UPDATE");
        AssessmentVersion version = versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        return resolve(request, version).validation();
    }

    @Transactional(readOnly = true)
    public AssessmentPaperValidationResponse validateSaved(UUID assessmentId, UUID versionId) {
        Assessment assessment = loadAssessment(assessmentId, "ASSESSMENT_UPDATE", false);
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_UPDATE");
        AssessmentVersion version = versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        AssessmentPaperConfig config = configRepository.findByVersionId(versionId).orElse(null);
        if (config == null) {
            boolean cbt = sessionRepository.findDetailedByVersionId(versionId).stream()
                    .flatMap(session -> session.getClassSections().stream())
                    .anyMatch(link -> "CBT".equals(link.getDeliveryModeSnapshot().name()));
            List<ValidationIssueResponse> errors = cbt
                    ? List.of(issue("CBT_PAPER_REQUIRED",
                        "A CBT assessment version must have a paper configuration.", "paper"))
                    : List.of();
            return new AssessmentPaperValidationResponse(errors.isEmpty(), BigDecimal.ZERO,
                    errors, List.of(), OffsetDateTime.now());
        }
        AssessmentPaperRequest request = toRequest(versionId, config);
        return resolve(request, version).validation();
    }

    @Transactional(readOnly = true)
    public AssessmentPaperSnapshotResponse snapshotSummary(UUID versionId) {
        return snapshotRepository.findByVersionId(versionId).map(snapshot -> {
            AssessmentVersion version = versionRepository.findById(versionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
            return new AssessmentPaperSnapshotResponse(versionId, version.getVersionNumber(),
                    snapshot.getSnapshotSha256(), candidatePaperRepository.countBySnapshotId(snapshot.getId()),
                    snapshot.getCreatedAt());
        }).orElse(null);
    }

    @Transactional(readOnly = true)
    public AssessmentPaperResponse preview(
            UUID assessmentId, UUID versionId, AssessmentPaperRequest request) {
        Assessment assessment = loadAssessment(assessmentId, "ASSESSMENT_VIEW", false);
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_VIEW");
        AssessmentVersion version = versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        ResolvedPaper resolved = resolve(request, version);
        if (!resolved.validation().valid()) {
            throw new IllegalArgumentException(validationMessage(resolved.validation()));
        }
        return toResponse(versionId, request, resolved);
    }

    @Transactional(readOnly = true)
    public AssessmentPaperResponse get(UUID assessmentId, UUID versionId) {
        Assessment assessment = loadAssessment(assessmentId, "ASSESSMENT_VIEW", false);
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_VIEW");
        AssessmentVersion version = versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        AssessmentPaperConfig config = configRepository.findByVersionId(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("No paper is configured for this version."));
        AssessmentPaperRequest request = toRequest(versionId, config);
        return toResponse(versionId, request, withPersistedIds(versionId, resolve(request, version)));
    }

    @Transactional(readOnly = true)
    public List<AssessmentPaperTemplateResponse> templates(UUID assessmentId) {
        Assessment assessment = loadAssessment(assessmentId, "ASSESSMENT_VIEW", false);
        return templateRepository
                .findByOrganizationIdAndArchivedAtIsNullOrderByName(assessment.getOrganization().getId())
                .stream().map(this::templateResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<AssessmentPaperTemplateResponse> templatesForOrganization() {
        AuthenticatedUser actor = requiredActor();
        return templateRepository
                .findByOrganizationIdAndArchivedAtIsNullOrderByName(actor.organizationId())
                .stream().map(this::templateResponse).toList();
    }

    @Transactional
    public AssessmentPaperTemplateResponse createTemplate(AssessmentPaperTemplateRequest request) {
        AuthenticatedUser actor = requiredActor();
        requireOrganizationTemplatePermission(actor);
        validateTemplate(request);
        if (templateRepository.existsByOrganizationIdAndNameIgnoreCaseAndArchivedAtIsNull(
                actor.organizationId(), request.name().trim())) {
            throw new ConflictException("A paper template with this name already exists.");
        }
        if (request.defaultTemplate()) clearDefaultTemplate(actor.organizationId());
        AssessmentPaperTemplate template = new AssessmentPaperTemplate();
        template.setOrganizationId(actor.organizationId());
        template.setName(request.name().trim());
        template.setTemplateJson(writeJson(request.template()));
        template.setDefaultTemplate(request.defaultTemplate());
        template.setCreatedBy(actor.userId());
        template.setCreatedAt(OffsetDateTime.now());
        template.setUpdatedAt(OffsetDateTime.now());
        return templateResponse(templateRepository.save(template));
    }

    @Transactional
    public AssessmentPaperTemplateResponse updateTemplate(
            UUID templateId, AssessmentPaperTemplateRequest request) {
        AuthenticatedUser actor = requiredActor();
        requireOrganizationTemplatePermission(actor);
        validateTemplate(request);
        AssessmentPaperTemplate template = templateRepository
                .findByIdAndOrganizationIdAndArchivedAtIsNull(templateId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Paper template not found."));
        if (templateRepository.existsByOrganizationIdAndNameIgnoreCaseAndArchivedAtIsNullAndIdNot(
                actor.organizationId(), request.name().trim(), templateId)) {
            throw new ConflictException("A paper template with this name already exists.");
        }
        if (request.defaultTemplate()) clearDefaultTemplate(actor.organizationId());
        template.setName(request.name().trim());
        template.setTemplateJson(writeJson(request.template()));
        template.setDefaultTemplate(request.defaultTemplate());
        template.setUpdatedAt(OffsetDateTime.now());
        return templateResponse(templateRepository.save(template));
    }

    @Transactional
    public void archiveTemplate(UUID templateId) {
        AuthenticatedUser actor = requiredActor();
        requireOrganizationTemplatePermission(actor);
        AssessmentPaperTemplate template = templateRepository
                .findByIdAndOrganizationIdAndArchivedAtIsNull(templateId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Paper template not found."));
        template.setArchivedAt(OffsetDateTime.now());
        template.setDefaultTemplate(false);
        template.setUpdatedAt(OffsetDateTime.now());
        templateRepository.save(template);
    }

    @Transactional
    public AssessmentPaperSnapshotResponse publishSnapshot(Assessment assessment, AssessmentVersion version) {
        AssessmentPaperConfig config = configRepository.findByVersionId(version.getId()).orElse(null);
        if (config == null) {
            boolean cbt = sessionRepository.findDetailedByVersionId(version.getId()).stream()
                    .flatMap(session -> session.getClassSections().stream())
                    .anyMatch(link -> "CBT".equals(link.getDeliveryModeSnapshot().name()));
            if (cbt) throw new IllegalArgumentException(
                    "A CBT assessment version must have a validated question paper before publication.");
            return null;
        }
        if (!config.getOrganizationId().equals(assessment.getOrganization().getId())) {
            throw new ResourceNotFoundException("Assessment paper not found.");
        }
        AssessmentPaperRequest request = toRequest(version.getId(), config);
        ResolvedPaper resolved = withPersistedIds(version.getId(), resolve(request, version));
        if (!resolved.validation().valid()) {
            throw new IllegalArgumentException(validationMessage(resolved.validation()));
        }
        if (snapshotRepository.findByVersionId(version.getId()).isPresent()) {
            throw new ConflictException("A paper snapshot already exists for this assessment version.");
        }
        PaperData data = snapshotData(assessment, version, config, resolved);
        Variant printVariant = materializeVariant(data.paper(), data.answerKey(), null);
        AssessmentPaperSnapshot snapshot = new AssessmentPaperSnapshot();
        snapshot.setVersionId(version.getId());
        snapshot.setPaperJson(writeJson(data.paper()));
        snapshot.setAnswerKeyJson(writeJson(data.answerKey()));
        snapshot.setPrintPaperJson(writeJson(printVariant.paper()));
        snapshot.setPrintAnswerKeyJson(writeJson(printVariant.answerKey()));
        snapshot.setSnapshotSha256(hash(snapshot.getPaperJson() + "\n" + snapshot.getAnswerKeyJson()
                + "\n" + snapshot.getPrintPaperJson() + "\n" + snapshot.getPrintAnswerKeyJson()));
        snapshot.setPublishedBy(requiredActor().userId());
        snapshot = snapshotRepository.saveAndFlush(snapshot);

        for (ResolvedSection section : resolved.sections()) {
            for (ResolvedPool pool : section.pools()) {
                for (QuestionBankVersion candidate : pool.questions()) {
                    AssessmentPaperSnapshotQuestion link = new AssessmentPaperSnapshotQuestion();
                    link.setSnapshotId(snapshot.getId());
                    link.setQuestionVersionId(candidate.getId());
                    link.setPoolId(pool.persistedPoolId());
                    snapshotQuestionRepository.save(link);
                }
            }
        }
        for (AssessmentCandidate candidate : candidateRepository.findByVersionId(version.getId())) {
            if (Boolean.TRUE.equals(candidate.getIncluded())) {
                saveCandidateVariant(snapshot, data.paper(), data.answerKey(), candidate);
            }
        }
        return new AssessmentPaperSnapshotResponse(version.getId(), version.getVersionNumber(),
                snapshot.getSnapshotSha256(), candidatePaperRepository.countBySnapshotId(snapshot.getId()),
                OffsetDateTime.now());
    }

    @Transactional(readOnly = true)
    public RenderPaper renderPaper(
            UUID assessmentId, UUID versionId, UUID candidateId, boolean includeAnswerKey) {
        Assessment assessment = loadAssessment(assessmentId, "ASSESSMENT_VIEW", false);
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_VIEW");
        AssessmentVersion version = versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        if (version.getStatus() != AssessmentVersionStatus.PUBLISHED
                && version.getStatus() != AssessmentVersionStatus.SUPERSEDED) {
            throw new ResourceNotFoundException("No published paper exists for this version.");
        }
        AssessmentPaperSnapshot snapshot = snapshotRepository.findByVersionId(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("No published paper exists for this version."));
        String paper = snapshot.getPrintPaperJson();
        String answerKey = snapshot.getPrintAnswerKeyJson();
        if (candidateId != null) {
            AssessmentCandidate candidate = candidateRepository.findById(candidateId)
                    .filter(value -> value.getSession().getVersion().getId().equals(versionId)
                            && Boolean.TRUE.equals(value.getIncluded()))
                    .orElseThrow(() -> new ResourceNotFoundException("Candidate paper not found."));
            accessControl.requireVisibleCandidate(candidate, "ASSESSMENT_MANAGE_CANDIDATES");
            AssessmentCandidatePaper variant = candidatePaperRepository.findByCandidateId(candidate.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Candidate paper not found."));
            paper = variant.getPaperJson();
            answerKey = variant.getAnswerKeyJson();
        }
        return new RenderPaper(assessment.getName(), version.getVersionNumber(), snapshot.getSnapshotSha256(),
                paper, includeAnswerKey ? answerKey : null,
                assessment.getOrganization().getId());
    }

    @Transactional
    public void copyDraft(UUID sourceVersionId, UUID targetVersionId, UUID organizationId) {
        AssessmentPaperConfig sourceConfig = configRepository.findByVersionId(sourceVersionId).orElse(null);
        if (sourceConfig == null) return;
        AssessmentPaperConfig copyConfig = new AssessmentPaperConfig();
        copyConfig.setVersionId(targetVersionId);
        copyConfig.setOrganizationId(organizationId);
        copyConfig.setTemplateId(sourceConfig.getTemplateId());
        copyConfig.setBuildMode(sourceConfig.getBuildMode());
        copyConfig.setInstructions(sourceConfig.getInstructions());
        copyConfig.setDurationMinutes(sourceConfig.getDurationMinutes());
        copyConfig.setMaxAttempts(sourceConfig.getMaxAttempts());
        copyConfig.setNavigationMode(sourceConfig.getNavigationMode());
        copyConfig.setTotalMarks(sourceConfig.getTotalMarks());
        copyConfig.setUpdatedAt(OffsetDateTime.now());
        configRepository.save(copyConfig);

        Map<UUID, UUID> sectionIds = new HashMap<>();
        List<AssessmentPaperSection> sourceSections =
                sectionRepository.findByVersionIdOrderBySectionOrder(sourceVersionId);
        for (AssessmentPaperSection source : sourceSections) {
            AssessmentPaperSection copy = new AssessmentPaperSection();
            copy.setVersionId(targetVersionId);
            copy.setSubjectId(source.getSubjectId());
            copy.setClassId(source.getClassId());
            copy.setTitle(source.getTitle());
            copy.setInstructions(source.getInstructions());
            copy.setTimeGuidanceMinutes(source.getTimeGuidanceMinutes());
            copy.setSectionOrder(source.getSectionOrder());
            copy.setRequiredAnswerCount(source.getRequiredAnswerCount());
            copy = sectionRepository.saveAndFlush(copy);
            sectionIds.put(source.getId(), copy.getId());
        }
        List<AssessmentPaperPool> sourcePools = sourceSections.isEmpty() ? List.of()
                : poolRepository.findBySectionIdInOrderBySectionIdAscPoolOrderAsc(
                        sourceSections.stream().map(AssessmentPaperSection::getId).toList());
        Map<UUID, UUID> poolIds = new HashMap<>();
        for (AssessmentPaperPool source : sourcePools) {
            AssessmentPaperPool copy = new AssessmentPaperPool();
            copy.setSectionId(sectionIds.get(source.getSectionId()));
            copy.setPoolOrder(source.getPoolOrder());
            copy.setLabel(source.getLabel());
            copy.setSelectionStrategy(source.getSelectionStrategy());
            copy.setSelectionCount(source.getSelectionCount());
            copy.setCriteriaJson(source.getCriteriaJson());
            copy.setShuffleQuestions(source.isShuffleQuestions());
            copy.setShuffleOptions(source.isShuffleOptions());
            copy = poolRepository.saveAndFlush(copy);
            poolIds.put(source.getId(), copy.getId());
        }
        List<AssessmentPaperPoolQuestion> sourceQuestions = sourcePools.isEmpty() ? List.of()
                : poolQuestionRepository.findByPoolIdInOrderByPoolIdAscQuestionOrderAsc(
                        sourcePools.stream().map(AssessmentPaperPool::getId).toList());
        for (AssessmentPaperPoolQuestion source : sourceQuestions) {
            AssessmentPaperPoolQuestion copy = new AssessmentPaperPoolQuestion();
            copy.setPoolId(poolIds.get(source.getPoolId()));
            copy.setQuestionVersionId(source.getQuestionVersionId());
            copy.setQuestionOrder(source.getQuestionOrder());
            poolQuestionRepository.save(copy);
        }
    }

    private void saveCandidateVariant(
            AssessmentPaperSnapshot snapshot, JsonNode paper, JsonNode answerKey,
            AssessmentCandidate candidate) {
        Variant variant = materializeVariant(paper, answerKey, candidate);
        AssessmentCandidatePaper candidatePaper = new AssessmentCandidatePaper();
        candidatePaper.setSnapshotId(snapshot.getId());
        candidatePaper.setCandidateId(candidate.getId());
        candidatePaper.setPaperJson(writeJson(variant.paper()));
        candidatePaper.setAnswerKeyJson(writeJson(variant.answerKey()));
        candidatePaper.setVariantSha256(hash(candidatePaper.getPaperJson() + "\n"
                + candidatePaper.getAnswerKeyJson()));
        candidatePaperRepository.save(candidatePaper);
    }

    private PaperData snapshotData(
            Assessment assessment, AssessmentVersion version, AssessmentPaperConfig config,
            ResolvedPaper resolved) {
        Map<String, Object> paper = new LinkedHashMap<>();
        paper.put("versionId", version.getId());
        paper.put("versionNumber", version.getVersionNumber());
        paper.put("assessmentName", assessment.getName());
        paper.put("assessmentType", assessment.getAssessmentType().name());
        paper.put("organizationName", assessment.getOrganization().getName());
        paper.put("termName", assessment.getTerm().getName());
        paper.put("academicSessionName", assessment.getAcademicSession().getName());
        paper.put("instructions", config.getInstructions());
        paper.put("durationMinutes", config.getDurationMinutes());
        paper.put("maxAttempts", config.getMaxAttempts());
        paper.put("navigationMode", config.getNavigationMode().name());
        paper.put("totalMarks", config.getTotalMarks());
        var template = config.getTemplateId() == null
                ? templateRepository.findFirstByOrganizationIdAndDefaultTemplateTrueAndArchivedAtIsNull(
                        assessment.getOrganization().getId())
                : templateRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(
                        config.getTemplateId(), assessment.getOrganization().getId());
        paper.put("template", template
                .map(value -> readJson(value.getTemplateJson(), objectMapper.createObjectNode()))
                .orElse(null));

        List<Map<String, Object>> sections = new ArrayList<>();
        Map<String, Object> keysByPool = new LinkedHashMap<>();
        for (ResolvedSection section : resolved.sections()) {
            Map<String, Object> sectionJson = new LinkedHashMap<>();
            sectionJson.put("title", section.request().title());
            sectionJson.put("instructions", blankToEmpty(section.request().instructions()));
            sectionJson.put("subjectId", section.request().subjectId());
            sectionJson.put("subjectName", scheduleAccess.subject(section.request().subjectId()).getName());
            sectionJson.put("className", section.request().classId() == null ? null
                    : classesRepository.findByIdAndOrganizationId(
                            section.request().classId(), assessment.getOrganization().getId())
                    .map(value -> value.getName()).orElse(null));
            sectionJson.put("timeGuidanceMinutes", section.request().timeGuidanceMinutes());
            sectionJson.put("requiredAnswerCount", section.request().requiredAnswerCount());
            List<Map<String, Object>> pools = new ArrayList<>();
            for (ResolvedPool pool : section.pools()) {
                Map<String, Object> poolJson = new LinkedHashMap<>();
                poolJson.put("poolId", pool.persistedPoolId());
                poolJson.put("label", pool.request().label());
                poolJson.put("selectionCount", pool.request().selectionCount());
                poolJson.put("selectionStrategy", pool.request().selectionStrategy().name());
                poolJson.put("shuffleQuestions", pool.request().shuffleQuestions());
                poolJson.put("shuffleOptions", pool.request().shuffleOptions());
                List<Map<String, Object>> questionCandidates = new ArrayList<>();
                List<Map<String, Object>> poolKeys = new ArrayList<>();
                for (QuestionBankVersion question : pool.questions()) {
                    questionCandidates.add(questionPaperData(question));
                    Map<String, Object> answer = new LinkedHashMap<>();
                    answer.put("questionVersionId", question.getId());
                    answer.put("answerKey", readJson(question.getAnswerKeyJson(), objectMapper.createObjectNode()));
                    answer.put("markingRules", readJson(question.getMarkingRulesJson(), objectMapper.createObjectNode()));
                    poolKeys.add(answer);
                }
                poolJson.put("candidates", questionCandidates);
                pools.add(poolJson);
                keysByPool.put(pool.persistedPoolId().toString(), poolKeys);
            }
            sectionJson.put("pools", pools);
            sections.add(sectionJson);
        }
        paper.put("sections", sections);
        Map<String, Object> key = new LinkedHashMap<>();
        key.put("versionId", version.getId());
        key.put("versionNumber", version.getVersionNumber());
        key.put("pools", keysByPool);
        return new PaperData(objectMapper.valueToTree(paper), objectMapper.valueToTree(key));
    }

    private Map<String, Object> questionPaperData(QuestionBankVersion question) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("questionVersionId", question.getId());
        data.put("questionType", question.getQuestionType().name());
        data.put("subjectId", question.getSubjectId());
        data.put("classId", question.getClassId());
        data.put("maxMarks", question.getMaxMarks());
        data.put("prompt", readJson(question.getPromptJson(), objectMapper.createObjectNode()));
        data.put("options", readJson(question.getOptionsJson(), objectMapper.createArrayNode()));
        data.put("topics", jdbcTemplate.query("""
                SELECT topic_id FROM question_bank_version_topics
                WHERE organization_id = ? AND version_id = ? ORDER BY topic_id
                """, (rs, row) -> rs.getObject(1, UUID.class), question.getOrganizationId(), question.getId()));
        data.put("media", jdbcTemplate.query("""
                SELECT asset_id, media_role, sort_order
                FROM question_bank_version_media
                WHERE organization_id = ? AND version_id = ?
                ORDER BY sort_order, asset_id
                """, (rs, row) -> Map.of(
                        "assetId", rs.getObject("asset_id", UUID.class),
                        "role", rs.getString("media_role"),
                        "sortOrder", rs.getInt("sort_order")),
                question.getOrganizationId(), question.getId()));
        return data;
    }

    private Variant materializeVariant(
            JsonNode paper, JsonNode answerKey, AssessmentCandidate candidateContext) {
        ObjectNode variantPaper = objectMapper.createObjectNode();
        paper.properties().forEach(entry -> {
            if (!"sections".equals(entry.getKey())) {
                variantPaper.set(entry.getKey(), entry.getValue().deepCopy());
            }
        });
        ArrayNode variantSections = objectMapper.createArrayNode();
        ArrayNode variantKeys = objectMapper.createArrayNode();
        int questionNumber = 1;
        JsonNode keyPools = answerKey.path("pools");
        for (JsonNode sourceSection : paper.path("sections")) {
            ObjectNode section = objectMapper.createObjectNode();
            sourceSection.properties().forEach(entry -> {
                if (!"pools".equals(entry.getKey())) section.set(entry.getKey(), entry.getValue().deepCopy());
            });
            ArrayNode sectionQuestions = objectMapper.createArrayNode();
            for (JsonNode pool : sourceSection.path("pools")) {
                List<JsonNode> candidates = new ArrayList<>();
                for (JsonNode candidate : pool.path("candidates")) {
                    candidates.add(candidate.deepCopy());
                }
                int count = pool.path("selectionCount").asInt();
                if ("BLUEPRINT".equals(pool.path("selectionStrategy").asString())) {
                    Collections.shuffle(candidates, RANDOM);
                    candidates = new ArrayList<>(candidates.subList(0, count));
                } else if (candidates.size() != count) {
                    throw new IllegalStateException("Published fixed pool candidate count changed.");
                }
                if (pool.path("shuffleQuestions").asBoolean()) {
                    Collections.shuffle(candidates, RANDOM);
                }
                JsonNode poolKeys = keyPools.path(pool.path("poolId").asString());
                Map<String, JsonNode> keyByQuestion = new HashMap<>();
                poolKeys.forEach(key -> keyByQuestion.put(
                        key.path("questionVersionId").asString(), key));
                for (JsonNode candidate : candidates) {
                    ObjectNode question = (ObjectNode) candidate;
                    if (pool.path("shuffleOptions").asBoolean()) {
                        shuffleOptions(question.path("options"));
                    }
                    question.put("number", questionNumber++);
                    sectionQuestions.add(question);
                    JsonNode storedKey = keyByQuestion.get(candidate.path("questionVersionId").asString());
                    if (storedKey == null) {
                        throw new IllegalStateException("Published question is missing its marking key.");
                    }
                    ObjectNode numberedKey = objectMapper.createObjectNode();
                    numberedKey.put("number", question.path("number").asInt());
                    numberedKey.set("questionVersionId", candidate.path("questionVersionId").deepCopy());
                    numberedKey.set("answerKey", storedKey.path("answerKey").deepCopy());
                    numberedKey.set("markingRules", storedKey.path("markingRules").deepCopy());
                    variantKeys.add(numberedKey);
                }
            }
            section.set("questions", sectionQuestions);
            variantSections.add(section);
        }
        if (candidateContext != null) {
            AssessmentSession session = candidateContext.getSession();
            ObjectNode sitting = objectMapper.createObjectNode();
            sitting.put("assessmentDate", session.getAssessmentDate().toString());
            sitting.put("startTime", session.getStartTime().toString());
            sitting.put("endTime", session.getEndTime().toString());
            sitting.put("subjectName", session.getSubject().getName());
            if (session.getVenue() != null) sitting.put("venueName", session.getVenue().getName());
            ArrayNode classNames = objectMapper.createArrayNode();
            session.getClassSections().stream()
                    .map(link -> link.getClassSection())
                    .map(section -> section.getClasses().getName())
                    .distinct()
                    .sorted()
                    .forEach(classNames::add);
            sitting.set("classNames", classNames);
            variantPaper.set("sitting", sitting);
            if (candidateContext.getStudentProfile() != null) {
                ObjectNode candidateData = objectMapper.createObjectNode();
                candidateData.put("name", String.join(" ",
                        candidateContext.getStudentProfile().getFirstName(),
                        candidateContext.getStudentProfile().getOtherNames() == null
                                ? "" : candidateContext.getStudentProfile().getOtherNames(),
                        candidateContext.getStudentProfile().getLastName())
                        .replaceAll("\\s+", " ").trim());
                candidateData.put("admissionNumber",
                        candidateContext.getStudentProfile().getAdmissionNumber());
                variantPaper.set("candidate", candidateData);
            }
        }
        variantPaper.set("sections", variantSections);
        ObjectNode keyRoot = objectMapper.createObjectNode();
        keyRoot.set("versionId", answerKey.path("versionId").deepCopy());
        keyRoot.set("versionNumber", answerKey.path("versionNumber").deepCopy());
        keyRoot.set("questions", variantKeys);
        return new Variant(variantPaper, keyRoot);
    }

    private void shuffleOptions(JsonNode options) {
        if (options instanceof ArrayNode array) {
            shuffleArray(array);
            return;
        }
        if (options instanceof ObjectNode object) {
            for (String field : List.of("leftItems", "rightItems", "items")) {
                JsonNode value = object.get(field);
                if (value instanceof ArrayNode array) shuffleArray(array);
            }
        }
    }

    private void shuffleArray(ArrayNode array) {
        List<JsonNode> values = new ArrayList<>();
        array.forEach(values::add);
        Collections.shuffle(values, RANDOM);
        array.removeAll();
        values.forEach(array::add);
    }

    private ResolvedPaper resolve(AssessmentPaperRequest request, AssessmentVersion version) {
        List<ValidationIssueResponse> errors = new ArrayList<>();
        List<ValidationIssueResponse> warnings = new ArrayList<>();
        List<ResolvedSection> resolvedSections = new ArrayList<>();
        if (request != null && request.maxAttempts() != null && request.maxAttempts() < 1) {
            errors.add(issue("PAPER_MAX_ATTEMPTS_INVALID",
                    "Maximum attempts must be a positive whole number.", "maxAttempts"));
        }
        if (request == null || request.sections() == null || request.sections().isEmpty()) {
            errors.add(issue("PAPER_SECTIONS_REQUIRED", "At least one paper section is required.", "sections"));
            return resolved(version, List.of(), errors, warnings, BigDecimal.ZERO);
        }
        if (request.templateId() != null) {
            templateRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(
                    request.templateId(), version.getAssessment().getOrganization().getId())
                    .orElseGet(() -> {
                        errors.add(issue("PAPER_TEMPLATE_NOT_FOUND",
                                "The selected template is not available in this school.", "templateId"));
                        return null;
                    });
        }
        Set<Integer> sectionOrders = new HashSet<>();
        Set<UUID> allCandidateIds = new HashSet<>();
        boolean hasFixed = false;
        boolean hasBlueprint = false;
        BigDecimal calculatedTotal = BigDecimal.ZERO;
        int totalQuestionCount = 0;
        int summedTimeGuidance = 0;
        Set<UUID> assessmentClassIds = version.getAssessment().getClassSections().stream()
                .map(link -> link.getClassSection().getClasses().getId())
                .collect(java.util.stream.Collectors.toSet());

        for (AssessmentPaperSectionRequest sectionRequest : request.sections()) {
            if (sectionRequest == null) continue;
            if (!sectionOrders.add(sectionRequest.sectionOrder())) {
                errors.add(issue("DUPLICATE_SECTION_ORDER",
                        "Section order values must be unique.", "sections.sectionOrder"));
            }
            if (sectionRequest.classId() != null
                    && (!assessmentClassIds.contains(sectionRequest.classId())
                    || classesRepository.findByIdAndOrganizationId(
                            sectionRequest.classId(), version.getAssessment().getOrganization().getId()).isEmpty())) {
                errors.add(issue("PAPER_SECTION_CLASS_INVALID",
                        "The section class is not available within the question bank scope.",
                        "sections.classId"));
            }
            List<ResolvedPool> pools = new ArrayList<>();
            List<BigDecimal> selectedMarks = new ArrayList<>();
            Set<Integer> poolOrders = new HashSet<>();
            for (AssessmentPaperPoolRequest poolRequest : sectionRequest.pools()) {
                if (poolRequest == null) continue;
                if (!poolOrders.add(poolRequest.poolOrder())) {
                    errors.add(issue("DUPLICATE_POOL_ORDER",
                            "Pool order values must be unique within a section.", "sections.pools.poolOrder"));
                }
                List<QuestionBankVersion> candidates;
                if (poolRequest.selectionStrategy() == AssessmentPaperSelectionStrategy.FIXED) {
                    hasFixed = true;
                    if (poolRequest.blueprint() != null
                            || poolRequest.questionVersionIds() == null
                            || poolRequest.questionVersionIds().isEmpty()
                            || poolRequest.questionVersionIds().size() != poolRequest.selectionCount()) {
                        errors.add(issue("FIXED_POOL_SELECTION",
                                "Fixed pools require exactly selectionCount question versions and no blueprint.",
                                "sections.pools.questionVersionIds"));
                        candidates = List.of();
                    } else {
                        candidates = resolveFixedQuestions(sectionRequest, poolRequest, errors);
                    }
                } else {
                    hasBlueprint = true;
                    if (poolRequest.blueprint() == null
                            || (poolRequest.questionVersionIds() != null && !poolRequest.questionVersionIds().isEmpty())) {
                        errors.add(issue("BLUEPRINT_POOL_SELECTION",
                                "Blueprint pools require blueprint criteria and cannot list fixed question versions.",
                                "sections.pools.blueprint"));
                        candidates = List.of();
                    } else {
                        candidates = resolveBlueprintQuestions(
                                version.getAssessment(), sectionRequest, poolRequest, errors);
                    }
                }
                if (candidates.size() < poolRequest.selectionCount()) {
                    errors.add(issue("PAPER_POOL_TOO_SMALL",
                            "A question pool has fewer eligible questions than its selection count.",
                            "sections.pools.selectionCount"));
                }
                for (QuestionBankVersion candidate : candidates) {
                    if (!allCandidateIds.add(candidate.getId())) {
                        errors.add(issue("DUPLICATE_PAPER_QUESTION",
                                "The same question version cannot appear in more than one pool.",
                                "sections.pools.questionVersionIds"));
                    }
                }
                if (poolRequest.selectionStrategy() == AssessmentPaperSelectionStrategy.FIXED) {
                    candidates.forEach(question -> selectedMarks.add(question.getMaxMarks()));
                } else if (!candidates.isEmpty()) {
                    BigDecimal marks = candidates.getFirst().getMaxMarks();
                    if (candidates.stream().anyMatch(question -> question.getMaxMarks().compareTo(marks) != 0)) {
                        errors.add(issue("BLUEPRINT_MARKS_NOT_EQUIVALENT",
                                "Every question in a randomized pool must have identical marks.",
                                "sections.pools.blueprint"));
                    }
                    for (int i = 0; i < poolRequest.selectionCount(); i++) selectedMarks.add(marks);
                }
                if (poolRequest.selectionCount() > 0) totalQuestionCount += poolRequest.selectionCount();
                pools.add(new ResolvedPool(poolRequest, candidates, null));
            }
            if (sectionRequest.requiredAnswerCount() != null
                    && sectionRequest.requiredAnswerCount() > totalQuestionCountFor(pools)) {
                errors.add(issue("SECTION_ANSWER_COUNT_EXCEEDED",
                        "The required answer count cannot exceed the number of questions presented.",
                        "sections.requiredAnswerCount"));
            }
            if (sectionRequest.requiredAnswerCount() != null
                    && sectionRequest.requiredAnswerCount() < selectedMarks.size()
                    && !selectedMarks.isEmpty()) {
                BigDecimal marks = selectedMarks.getFirst();
                if (selectedMarks.stream().anyMatch(value -> value.compareTo(marks) != 0)) {
                    errors.add(issue("OPTIONAL_QUESTION_MARKS_NOT_EQUIVALENT",
                            "Optional questions in a section must have equal marks to keep candidate totals equivalent.",
                            "sections.requiredAnswerCount"));
                } else {
                    calculatedTotal = calculatedTotal.add(
                            marks.multiply(BigDecimal.valueOf(sectionRequest.requiredAnswerCount())));
                }
            } else {
                calculatedTotal = calculatedTotal.add(selectedMarks.stream()
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
            if (sectionRequest.timeGuidanceMinutes() != null) {
                summedTimeGuidance += sectionRequest.timeGuidanceMinutes();
            }
            resolvedSections.add(new ResolvedSection(sectionRequest, pools));
        }
        if (request.buildMode() == AssessmentPaperBuildMode.MANUAL && hasBlueprint
                || request.buildMode() == AssessmentPaperBuildMode.BLUEPRINT && hasFixed
                || request.buildMode() == AssessmentPaperBuildMode.HYBRID && (!hasFixed || !hasBlueprint)) {
            errors.add(issue("PAPER_BUILD_MODE_MISMATCH",
                    "The selected build mode does not match the fixed and blueprint pools.",
                    "buildMode"));
        }
        if (calculatedTotal.compareTo(request.totalMarks()) != 0) {
            errors.add(issue("PAPER_TOTAL_MARKS_MISMATCH",
                    "Configured total marks do not match the section and question marks.",
                    "totalMarks"));
        }
        if (request.durationMinutes() != null && summedTimeGuidance > request.durationMinutes()) {
            warnings.add(issue("PAPER_TIME_GUIDANCE_EXCEEDS_DURATION",
                    "The sum of section time guidance exceeds the examination duration.",
                    "sections.timeGuidanceMinutes"));
        }
        if (totalQuestionCount > MAX_QUESTIONS_PER_PAPER) {
            errors.add(issue("PAPER_TOO_MANY_QUESTIONS",
                    "A paper cannot present more than 300 questions.", "sections"));
        }
        return resolved(version, resolvedSections, errors, warnings, calculatedTotal);
    }

    private List<QuestionBankVersion> resolveFixedQuestions(
            AssessmentPaperSectionRequest section,
            AssessmentPaperPoolRequest pool,
            List<ValidationIssueResponse> errors) {
        List<QuestionBankVersion> questions = new ArrayList<>();
        Set<UUID> ids = new LinkedHashSet<>(pool.questionVersionIds());
        if (ids.size() != pool.questionVersionIds().size()) {
            errors.add(issue("DUPLICATE_FIXED_QUESTION",
                    "A fixed pool cannot contain the same question version twice.",
                    "sections.pools.questionVersionIds"));
        }
        for (UUID id : ids) {
            try {
                questions.add(questionBankService.requireApprovedVersionForAssessment(
                        id, section.subjectId(), section.classId()));
            } catch (ResourceNotFoundException | AccessDeniedException exception) {
                errors.add(issue("PAPER_QUESTION_NOT_AVAILABLE",
                        "A selected question is unavailable or outside the active question bank scope.",
                        "sections.pools.questionVersionIds"));
            }
        }
        return questions;
    }

    private List<QuestionBankVersion> resolveBlueprintQuestions(
            Assessment assessment,
            AssessmentPaperSectionRequest section,
            AssessmentPaperPoolRequest pool,
            List<ValidationIssueResponse> errors) {
        AssessmentPaperBlueprintRequest blueprint = pool.blueprint();
        UUID classId = blueprint.classId() == null ? section.classId() : blueprint.classId();
        if (section.classId() != null && !section.classId().equals(classId)) {
            errors.add(issue("BLUEPRINT_CLASS_MISMATCH",
                    "Blueprint class must match the section class.", "sections.pools.blueprint.classId"));
            return List.of();
        }
        if (blueprint.minimumMarks() != null && blueprint.maximumMarks() != null
                && blueprint.minimumMarks().compareTo(blueprint.maximumMarks()) > 0) {
            errors.add(issue("BLUEPRINT_MARKS_RANGE_INVALID",
                    "Minimum marks cannot exceed maximum marks.", "sections.pools.blueprint"));
            return List.of();
        }
        try {
            return questionBankService.findApprovedVersionsForAssessment(
                    section.subjectId(), classId,
                    blueprint.topicIds() == null ? List.of() : blueprint.topicIds(),
                    blueprint.difficulty(), blueprint.questionType(),
                    blueprint.minimumMarks(), blueprint.maximumMarks(),
                    blueprint.curriculumRevisionId(), blueprint.curriculumWeekId(),
                    blueprint.curriculumItemId(),
                    assessment.getAcademicSession().getId(), assessment.getTerm().getId());
        } catch (AccessDeniedException exception) {
            throw exception;
        } catch (IllegalArgumentException | ResourceNotFoundException exception) {
            errors.add(issue("BLUEPRINT_CRITERIA_INVALID",
                    "Blueprint criteria are invalid or outside the question bank scope.",
                    "sections.pools.blueprint"));
            return List.of();
        }
    }

    private int totalQuestionCountFor(List<ResolvedPool> pools) {
        return pools.stream().mapToInt(pool -> pool.request().selectionCount()).sum();
    }

    private AssessmentPaperResponse toResponse(
            UUID versionId, AssessmentPaperRequest request, ResolvedPaper resolved) {
        List<AssessmentPaperResponse.Section> sections = resolved.sections().stream()
                .sorted(Comparator.comparingInt(section -> section.request().sectionOrder()))
                .map(section -> new AssessmentPaperResponse.Section(
                        sectionId(versionId, section.request().sectionOrder()),
                        section.request().subjectId(),
                        section.request().classId(),
                        section.request().title(),
                        blankToEmpty(section.request().instructions()),
                        section.request().timeGuidanceMinutes(),
                        section.request().sectionOrder(),
                        section.request().requiredAnswerCount(),
                        section.pools().stream()
                                .sorted(Comparator.comparingInt(pool -> pool.request().poolOrder()))
                                .map(pool -> new AssessmentPaperResponse.Pool(
                                        pool.persistedPoolId(),
                                        pool.request().label(),
                                        pool.request().poolOrder(),
                                        pool.request().selectionStrategy(),
                                        pool.request().selectionCount(),
                                        pool.request().blueprint() == null ? null
                                                : objectMapper.valueToTree(pool.request().blueprint()),
                                        pool.request().shuffleQuestions(),
                                        pool.request().shuffleOptions(),
                                        pool.request().selectionStrategy()
                                                == AssessmentPaperSelectionStrategy.FIXED
                                                ? pool.questions().stream().map(this::questionResponse).toList()
                                                : List.of()))
                                .toList()))
                .toList();
        return new AssessmentPaperResponse(versionId, request.buildMode(), request.templateId(),
                blankToEmpty(request.instructions()), request.durationMinutes(),
                effectiveMaxAttempts(request.maxAttempts()),
                effectiveNavigationMode(request.navigationMode()), request.totalMarks(), sections);
    }

    private AssessmentPaperResponse.Question questionResponse(QuestionBankVersion question) {
        return new AssessmentPaperResponse.Question(question.getId(), question.getQuestionType(),
                question.getMaxMarks(), readJson(question.getPromptJson(), objectMapper.createObjectNode()),
                readJson(question.getOptionsJson(), objectMapper.createArrayNode()));
    }

    private AssessmentPaperRequest toRequest(UUID versionId, AssessmentPaperConfig config) {
        List<AssessmentPaperSectionRequest> sections = new ArrayList<>();
        for (AssessmentPaperSection section : sectionRepository.findByVersionIdOrderBySectionOrder(versionId)) {
            List<AssessmentPaperPoolRequest> pools = new ArrayList<>();
            for (AssessmentPaperPool pool : poolRepository.findBySectionIdOrderByPoolOrder(section.getId())) {
                AssessmentPaperBlueprintRequest blueprint = pool.getSelectionStrategy()
                        == AssessmentPaperSelectionStrategy.BLUEPRINT
                        ? readJson(pool.getCriteriaJson(), AssessmentPaperBlueprintRequest.class) : null;
                List<UUID> questionIds = pool.getSelectionStrategy() == AssessmentPaperSelectionStrategy.FIXED
                        ? poolQuestionRepository.findByPoolIdOrderByQuestionOrder(pool.getId()).stream()
                            .map(AssessmentPaperPoolQuestion::getQuestionVersionId).toList()
                        : List.of();
                pools.add(new AssessmentPaperPoolRequest(pool.getLabel(), pool.getPoolOrder(),
                        pool.getSelectionStrategy(), pool.getSelectionCount(), blueprint, questionIds,
                        pool.isShuffleQuestions(), pool.isShuffleOptions()));
            }
            sections.add(new AssessmentPaperSectionRequest(section.getSubjectId(), section.getClassId(),
                    section.getTitle(), section.getInstructions(), section.getTimeGuidanceMinutes(),
                    section.getSectionOrder(), section.getRequiredAnswerCount(), pools));
        }
        return new AssessmentPaperRequest(config.getBuildMode(), config.getTemplateId(), config.getInstructions(),
                config.getDurationMinutes(), config.getMaxAttempts(), config.getNavigationMode(),
                config.getTotalMarks(), sections);
    }

    private int effectiveMaxAttempts(Integer maxAttempts) {
        return maxAttempts == null ? 1 : maxAttempts;
    }

    private AssessmentNavigationMode effectiveNavigationMode(AssessmentNavigationMode navigationMode) {
        return navigationMode == null ? AssessmentNavigationMode.FREE : navigationMode;
    }

    private AssessmentPaperTemplateResponse templateResponse(AssessmentPaperTemplate template) {
        return new AssessmentPaperTemplateResponse(template.getId(), template.getName(),
                readJson(template.getTemplateJson(), objectMapper.createObjectNode()),
                template.isDefaultTemplate(), template.getCreatedAt(), template.getUpdatedAt());
    }

    private void validateTemplate(AssessmentPaperTemplateRequest request) {
        if (request.template() == null || !request.template().isObject()) {
            throw new IllegalArgumentException("template must be a JSON object.");
        }
        request.template().properties().forEach(entry -> {
            if (!TEMPLATE_FIELDS.contains(entry.getKey())) {
                throw new IllegalArgumentException("Unsupported paper template field: " + entry.getKey());
            }
        });
        JsonNode color = request.template().get("accentColor");
        if (color != null && (!color.isString()
                || !color.asString().matches("^#[0-9A-Fa-f]{6}$"))) {
            throw new IllegalArgumentException("accentColor must be a six-digit hex color.");
        }
        JsonNode header = request.template().get("headerText");
        JsonNode footer = request.template().get("footerText");
        if (header != null && (!header.isString() || header.asString().length() > 500)
                || footer != null && (!footer.isString() || footer.asString().length() > 500)) {
            throw new IllegalArgumentException("Template header and footer text must be 500 characters or fewer.");
        }
        JsonNode font = request.template().get("fontFamily");
        if (font != null && (!font.isString() || !Set.of(
                "Arial", "Helvetica", "Times New Roman", "Georgia", "serif", "sans-serif")
                .contains(font.asString()))) {
            throw new IllegalArgumentException("fontFamily is not supported.");
        }
        if (request.template().toString().length() > 4000) {
            throw new IllegalArgumentException("Template settings exceed the allowed size.");
        }
    }

    private void clearDefaultTemplate(UUID organizationId) {
        templateRepository.findByOrganizationIdAndArchivedAtIsNullOrderByName(organizationId).stream()
                .filter(AssessmentPaperTemplate::isDefaultTemplate)
                .forEach(template -> {
                    template.setDefaultTemplate(false);
                    template.setUpdatedAt(OffsetDateTime.now());
                    templateRepository.save(template);
                });
    }

    private AssessmentVersion editableVersion(UUID assessmentId, UUID versionId) {
        AssessmentVersion version = versionRepository.findForUpdate(versionId)
                .filter(value -> value.getAssessment().getId().equals(assessmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        if (version.getStatus() != AssessmentVersionStatus.DRAFT
                && version.getStatus() != AssessmentVersionStatus.VALIDATED) {
            throw new ConflictException("Published assessment papers are immutable; create a correction version.");
        }
        return version;
    }

    private AuthenticatedUser requiredActor() {
        AuthenticatedUser actor = securityContextHelper.getAuthenticatedUser();
        if (actor == null) throw new AccessDeniedException("Authentication is required.");
        return actor;
    }

    private Assessment loadAssessment(UUID assessmentId, String permission, boolean lock) {
        Assessment assessment = (lock
                ? assessmentRepository.findForUpdate(assessmentId)
                : assessmentRepository.findByIdAndBranchId(assessmentId, scheduleAccess.branchId()))
                .filter(value -> value.getOrganization() != null
                        && value.getOrganization().getId().equals(scheduleAccess.organizationId())
                        && value.getBranch() != null
                        && value.getBranch().getId().equals(scheduleAccess.branchId()))
                .orElseThrow(() -> new ResourceNotFoundException("Assessment not found on this branch."));
        accessControl.requireVisibleAssessment(assessment, permission);
        return assessment;
    }

    private void requireOrganizationTemplatePermission(AuthenticatedUser actor) {
        if (!authorizationService.hasOrganizationPermission(
                actor.userId(), actor.organizationId(), null, "ASSESSMENT_PAPER_TEMPLATE_MANAGE")) {
            throw new AccessDeniedException(
                    "Organization-scoped assessment paper template permission is required.");
        }
    }

    private ResolvedPaper withPersistedIds(UUID versionId, ResolvedPaper resolved) {
        List<AssessmentPaperSection> storedSections =
                sectionRepository.findByVersionIdOrderBySectionOrder(versionId);
        Map<Integer, AssessmentPaperSection> sectionsByOrder = new HashMap<>();
        storedSections.forEach(section -> sectionsByOrder.put(section.getSectionOrder(), section));
        List<ResolvedSection> sections = resolved.sections().stream().map(section -> {
            AssessmentPaperSection stored = sectionsByOrder.get(section.request().sectionOrder());
            if (stored == null) return section;
            List<AssessmentPaperPool> storedPools =
                    poolRepository.findBySectionIdOrderByPoolOrder(stored.getId());
            Map<Integer, UUID> poolIds = new HashMap<>();
            storedPools.forEach(pool -> poolIds.put(pool.getPoolOrder(), pool.getId()));
            List<ResolvedPool> pools = section.pools().stream()
                    .map(pool -> new ResolvedPool(pool.request(), pool.questions(),
                            poolIds.get(pool.request().poolOrder())))
                    .toList();
            return new ResolvedSection(section.request(), pools);
        }).toList();
        return new ResolvedPaper(resolved.version(), sections, resolved.validation());
    }

    private UUID sectionId(UUID versionId, int sectionOrder) {
        return sectionRepository.findByVersionIdOrderBySectionOrder(versionId).stream()
                .filter(section -> section.getSectionOrder() == sectionOrder)
                .map(AssessmentPaperSection::getId)
                .findFirst().orElse(null);
    }

    private ResolvedPaper resolved(
            AssessmentVersion version, List<ResolvedSection> sections,
            List<ValidationIssueResponse> errors, List<ValidationIssueResponse> warnings,
            BigDecimal calculatedTotal) {
        return new ResolvedPaper(version, sections, new AssessmentPaperValidationResponse(
                errors.isEmpty(), calculatedTotal, List.copyOf(errors), List.copyOf(warnings), OffsetDateTime.now()));
    }

    private ValidationIssueResponse issue(String code, String message, String field) {
        return new ValidationIssueResponse(code, message, field, null);
    }

    private String validationMessage(AssessmentPaperValidationResponse validation) {
        return validation.errors().stream().map(ValidationIssueResponse::message)
                .reduce((left, right) -> left + " " + right)
                .orElse("The examination paper is invalid.");
    }

    private String blankToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String writeJson(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(String value, JsonNode fallback) {
        return value == null ? fallback : objectMapper.readTree(value);
    }

    private <T> T readJson(String value, Class<T> type) {
        return objectMapper.readValue(value, type);
    }

    private String hash(String value) {
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    public record RenderPaper(
            String assessmentName,
            int versionNumber,
            String snapshotSha256,
            String paperJson,
            String answerKeyJson,
            UUID organizationId) {
    }

    private record ResolvedPaper(
            AssessmentVersion version,
            List<ResolvedSection> sections,
            AssessmentPaperValidationResponse validation) {
    }

    private record ResolvedSection(
            AssessmentPaperSectionRequest request,
            List<ResolvedPool> pools) {
    }

    private record ResolvedPool(
            AssessmentPaperPoolRequest request,
            List<QuestionBankVersion> questions,
            UUID persistedPoolId) {
    }

    private record PaperData(JsonNode paper, JsonNode answerKey) {
    }

    private record Variant(JsonNode paper, JsonNode answerKey) {
    }
}
