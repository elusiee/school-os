package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.CreateAssessmentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.UpdateAssessmentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentChangeResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDetailResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentVersionDetailResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentVersionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.ClassSectionRefResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentChange;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentClassSection;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentChangeRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AssessmentService {

    private final AssessmentRepository assessmentRepository;
    private final AssessmentVersionRepository versionRepository;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentClassSectionRepository classSectionRepository;
    private final AssessmentSessionClassRepository sessionClassRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentInvigilatorRepository invigilatorRepository;
    private final AssessmentChangeRepository changeRepository;
    private final AssessmentValidationService validationService;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final AssessmentAccessService accessControl;
    @Autowired(required = false)
    private AssessmentPaperService paperService;

    @Autowired
    public AssessmentService(AssessmentRepository assessmentRepository,
                             AssessmentVersionRepository versionRepository,
                             AssessmentSessionRepository sessionRepository,
                             AssessmentClassSectionRepository classSectionRepository,
                             AssessmentSessionClassRepository sessionClassRepository,
                             AssessmentCandidateRepository candidateRepository,
                             AssessmentInvigilatorRepository invigilatorRepository,
                             AssessmentChangeRepository changeRepository,
                             AssessmentValidationService validationService,
                             ScheduleAccessService access,
                             AuditService audit,
                             AssessmentAccessService accessControl) {
        this.assessmentRepository = assessmentRepository;
        this.versionRepository = versionRepository;
        this.sessionRepository = sessionRepository;
        this.classSectionRepository = classSectionRepository;
        this.sessionClassRepository = sessionClassRepository;
        this.candidateRepository = candidateRepository;
        this.invigilatorRepository = invigilatorRepository;
        this.changeRepository = changeRepository;
        this.validationService = validationService;
        this.access = access;
        this.audit = audit;
        this.accessControl = accessControl;
    }

    /** Kept source-compatible for the pre-scope unit tests; no resource fence is applied. */
    public AssessmentService(AssessmentRepository assessmentRepository,
                             AssessmentVersionRepository versionRepository,
                             AssessmentSessionRepository sessionRepository,
                             AssessmentClassSectionRepository classSectionRepository,
                             AssessmentSessionClassRepository sessionClassRepository,
                             AssessmentCandidateRepository candidateRepository,
                             AssessmentInvigilatorRepository invigilatorRepository,
                             AssessmentChangeRepository changeRepository,
                             AssessmentValidationService validationService,
                             ScheduleAccessService access,
                             AuditService audit) {
        this(assessmentRepository, versionRepository, sessionRepository, classSectionRepository,
                sessionClassRepository, candidateRepository, invigilatorRepository, changeRepository,
                validationService, access, audit,
                new AssessmentAccessService(null, null, access, assessmentRepository,
                        classSectionRepository, sessionClassRepository, null, sessionRepository));
    }

    @Transactional(readOnly = true)
    public List<AssessmentSummaryResponse> list(UUID academicSessionId, UUID termId,
                                                boolean activeOnly) {
        AssessmentAccessService.SectionScope scope =
                accessControl.scope(AssessmentAccessService.VIEW_PERMISSION);
        return assessmentRepository.searchByBranch(access.branchId(), academicSessionId, termId,
                        activeOnly)
                .stream()
                .filter(assessment -> accessControl.isVisible(assessment, scope))
                .map(assessment -> {
                    List<AssessmentVersion> visibleVersions = versionRepository
                            .findByAssessmentIdOrderByVersionNumberDesc(assessment.getId()).stream()
                            .filter(version -> hasVisibleSessions(version, scope))
                            .toList();
                    return toSummary(assessment, visibleVersions,
                            classSectionRepository.findByAssessmentId(assessment.getId()), scope);
                })
                .toList();
    }

    @Transactional
    public AssessmentSummaryResponse create(CreateAssessmentRequest request) {
        UUID branchId = access.branchId();
        var academicSession = access.academicSession(request.academicSessionId());
        var term = access.term(request.termId());
        requireTermInSession(academicSession.getId(), term);
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("The assessment end date must not come before its start date.");
        }
        if (assessmentRepository.existsByBranchIdAndTermIdAndName(
                branchId, term.getId(), request.name().trim())) {
            throw new ConflictException("An assessment with this name already exists in this term.");
        }

        Assessment assessment = Assessment.builder()
                .organization(access.organization())
                .branch(access.branch())
                .academicSession(academicSession)
                .term(term)
                .name(request.name().trim())
                .assessmentType(request.assessmentType())
                .description(request.description())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .isActive(true)
                .createdBy(access.currentActor())
                .build();
        assessment = assessmentRepository.save(assessment);

        replaceClassSections(assessment, request.classSectionIds(), "ASSESSMENT_CREATE");
        AssessmentVersion version = AssessmentVersion.builder()
                .assessment(assessment)
                .versionNumber(1)
                .status(AssessmentVersionStatus.DRAFT)
                .createdBy(access.currentActor())
                .build();
        versionRepository.save(version);
        recordChange(assessment, version, "CREATED", "Assessment created.");

        audit.record(access.currentActor(), "CREATE", "ASSESSMENT", assessment.getId(),
                "Assessment created: " + assessment.getName());
        return toSummary(assessment, List.of(version),
                classSectionRepository.findByAssessmentId(assessment.getId()),
                accessControl.scope("ASSESSMENT_CREATE"));
    }

    @Transactional(readOnly = true)
    public AssessmentDetailResponse get(UUID assessmentId) {
        Assessment assessment = requireAssessment(assessmentId);
        AssessmentAccessService.SectionScope scope =
                accessControl.scope(AssessmentAccessService.VIEW_PERMISSION);
        List<AssessmentVersion> versions = versionRepository
                .findByAssessmentIdOrderByVersionNumberDesc(assessmentId).stream()
                .filter(version -> hasVisibleSessions(version, scope))
                .toList();
        return new AssessmentDetailResponse(
                toSummary(assessment, versions,
                        classSectionRepository.findByAssessmentId(assessmentId),
                        scope),
                versions.stream().map(version -> toVersionResponse(version, scope)).toList());
    }

    @Transactional
    public AssessmentSummaryResponse update(UUID assessmentId, UpdateAssessmentRequest request) {
        Assessment assessment = lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_UPDATE");
        if (request.name() != null && !request.name().isBlank()) {
            String name = request.name().trim();
            if (assessmentRepository.existsByBranchIdAndTermIdAndNameAndIdNot(
                    assessment.getBranch().getId(), assessment.getTerm().getId(), name, assessmentId)) {
                throw new ConflictException("An assessment with this name already exists in this term.");
            }
            assessment.setName(name);
        }
        if (request.assessmentType() != null) {
            assessment.setAssessmentType(request.assessmentType());
        }
        if (request.description() != null) {
            assessment.setDescription(request.description());
        }
        if (request.startDate() != null) {
            assessment.setStartDate(request.startDate());
        }
        if (request.endDate() != null) {
            assessment.setEndDate(request.endDate());
        }
        if (assessment.getEndDate().isBefore(assessment.getStartDate())) {
            throw new IllegalArgumentException("The assessment end date must not come before its start date.");
        }
        if (request.isActive() != null) {
            assessment.setIsActive(request.isActive());
        }
        requireSessionsWithinRange(assessment);

        Assessment saved = assessmentRepository.save(assessment);
        if (request.classSectionIds() != null) {
            replaceClassSections(saved, request.classSectionIds(), "ASSESSMENT_UPDATE");
        }
        recordChange(saved, null, "UPDATED", "Assessment details updated.");
        audit.record(access.currentActor(), "UPDATE", "ASSESSMENT", saved.getId(),
                "Assessment updated: " + saved.getName());
        List<AssessmentVersion> versions =
                versionRepository.findByAssessmentIdOrderByVersionNumberDesc(saved.getId());
        return toSummary(saved, versions, classSectionRepository.findByAssessmentId(saved.getId()),
                accessControl.scope("ASSESSMENT_UPDATE"));
    }

    @Transactional
    public void delete(UUID assessmentId) {
        Assessment assessment = accessControl.requireVisibleAssessment(assessmentId, "ASSESSMENT_DELETE");
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_DELETE");
        if (versionRepository.countHistoricallyPublished(assessmentId) > 0) {
            throw new ConflictException("This assessment has published versions and cannot be deleted. "
                    + "Keep it for historical reference.");
        }
        audit.record(access.currentActor(), "DELETE", "ASSESSMENT", assessment.getId(),
                "Assessment deleted: " + assessment.getName());
        assessmentRepository.delete(assessment);
    }

    @Transactional(readOnly = true)
    public List<AssessmentVersionResponse> listVersions(UUID assessmentId) {
        requireAssessment(assessmentId);
        AssessmentAccessService.SectionScope scope =
                accessControl.scope(AssessmentAccessService.VIEW_PERMISSION);
        return versionRepository.findByAssessmentIdOrderByVersionNumberDesc(assessmentId)
                .stream()
                .filter(version -> hasVisibleSessions(version, scope))
                .map(version -> toVersionResponse(version, scope))
                .toList();
    }

    @Transactional
    public AssessmentVersionDetailResponse createVersion(UUID assessmentId) {
        return createVersion(assessmentId, null);
    }

    @Transactional
    public AssessmentVersionDetailResponse createVersion(UUID assessmentId, String correctionReason) {
        Assessment assessment = lockAssessment(assessmentId, "ASSESSMENT_PUBLISH");
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_PUBLISH");
        AssessmentVersion latest = versionRepository
                .findFirstByAssessmentIdOrderByVersionNumberDesc(assessmentId).orElse(null);
        if (latest != null && latest.getStatus() == AssessmentVersionStatus.DRAFT) {
            throw new ConflictException("A draft version already exists. Edit that draft instead.");
        }
        AssessmentVersion source = latest != null
                && latest.getStatus() == AssessmentVersionStatus.PUBLISHED
                ? latest
                : versionRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionNumberDesc(
                        assessmentId, AssessmentVersionStatus.PUBLISHED)
                .orElse(latest);
        if (source != null && (correctionReason == null || correctionReason.isBlank())) {
            throw new IllegalArgumentException(
                    "A reason is required before creating a correction from a published assessment.");
        }
        AssessmentVersion version = newDraft(assessment, source);
        recordChange(assessment, version, "VERSION_CREATED",
                "Draft version " + version.getVersionNumber() + " created."
                        + (correctionReason == null ? "" : " Reason: " + correctionReason.trim()));
        return versionDetail(version);
    }

    @Transactional(readOnly = true)
    public AssessmentVersionDetailResponse getVersion(UUID assessmentId, UUID versionId) {
        requireAssessment(assessmentId);
        AssessmentVersion version = versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        return versionDetail(version, accessControl.scope(AssessmentAccessService.VIEW_PERMISSION));
    }

    @Transactional
    public ScheduleValidationResponse validateVersion(UUID assessmentId, UUID versionId) {
        Assessment assessment = lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_UPDATE");
        AssessmentVersion version = versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        requireEditable(version);
        ScheduleValidationResponse scheduleResult = validationService.validate(assessment, version);
        ScheduleValidationResponse result = scheduleResult;
        if (paperService != null) {
            var paperResult = paperService.validateSaved(assessmentId, versionId);
            List<com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse>
                    errors = new ArrayList<>(scheduleResult.errors());
            errors.addAll(paperResult.errors());
            List<com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse>
                    warnings = new ArrayList<>(scheduleResult.warnings());
            warnings.addAll(paperResult.warnings());
            result = new ScheduleValidationResponse(errors.isEmpty(), errors, warnings,
                    scheduleResult.validatedAt());
        }
        if (result.valid()) {
            version.setStatus(AssessmentVersionStatus.VALIDATED);
            version.setValidatedAt(OffsetDateTime.now());
            versionRepository.save(version);
            recordChange(assessment, version, "VALIDATED",
                    "Assessment version " + version.getVersionNumber() + " validated.");
            audit.record(access.currentActor(), "VALIDATE", "ASSESSMENT_VERSION", version.getId(),
                    "Assessment version validated: " + assessment.getName());
        }
        return result;
    }

    @Transactional
    public AssessmentVersionDetailResponse publish(UUID assessmentId, UUID versionId) {
        Assessment assessment = lockAssessment(assessmentId, "ASSESSMENT_PUBLISH");
        accessControl.requireAllVisibleAssessmentSections(assessment, "ASSESSMENT_PUBLISH");
        AssessmentVersion version = versionRepository.findForUpdate(versionId)
                .filter(v -> v.getAssessment().getId().equals(assessmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        requireEditable(version, "Only draft or validated versions can be published.");
        validationService.assertValid(assessment, version);
        if (paperService != null) {
            var paperValidation = paperService.validateSaved(assessmentId, versionId);
            if (!paperValidation.valid()) {
                throw new ScheduleValidationException("The assessment paper is invalid.",
                        paperValidation.errors());
            }
            paperService.publishSnapshot(assessment, version);
        }

        versionRepository.findFirstByAssessmentIdAndStatusOrderByVersionNumberDesc(
                        assessmentId, AssessmentVersionStatus.PUBLISHED)
                .filter(previous -> !previous.getId().equals(version.getId()))
                .ifPresent(previous -> {
                    previous.setStatus(AssessmentVersionStatus.SUPERSEDED);
                    previous.setSupersededAt(OffsetDateTime.now());
                    versionRepository.saveAndFlush(previous);
                });

        version.setStatus(AssessmentVersionStatus.PUBLISHED);
        version.setPublishedAt(OffsetDateTime.now());
        version.setPublishedBy(access.currentActor());
        AssessmentVersion saved = versionRepository.save(version);
        recordChange(assessment, saved, "PUBLISHED",
                "Assessment version " + saved.getVersionNumber() + " published.");
        audit.record(access.currentActor(), "PUBLISH", "ASSESSMENT_VERSION", saved.getId(),
                "Assessment published: " + assessment.getName());
        return versionDetail(saved);
    }

    @Transactional(readOnly = true)
    public List<AssessmentChangeResponse> changes(UUID assessmentId) {
        requireAssessment(assessmentId);
        return changeRepository.findByAssessmentIdOrderByCreatedAtDesc(assessmentId).stream()
                .map(change -> new AssessmentChangeResponse(
                        change.getId(),
                        change.getVersion() == null ? null : change.getVersion().getId(),
                        change.getActor() == null ? null : change.getActor().getId(),
                        ScheduleAccessService.displayName(change.getActor()),
                        change.getChangeType(),
                        change.getDetails(),
                        change.getCreatedAt()))
                .toList();
    }

    Assessment requireAssessment(UUID assessmentId) {
        return accessControl.requireVisibleAssessment(
                assessmentId, AssessmentAccessService.VIEW_PERMISSION);
    }

    AssessmentVersion requireCurrentVersion(Assessment assessment) {
        return versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(assessment.getId())
                .orElseThrow(() -> new ResourceNotFoundException("This assessment has no versions."));
    }

    Assessment lockAssessment(UUID assessmentId, String permissionCode) {
        Assessment assessment = assessmentRepository.findForUpdate(assessmentId)
                .filter(value -> value.getOrganization().getId().equals(access.organizationId())
                        && value.getBranch().getId().equals(access.branchId()))
                .orElseThrow(() -> new ResourceNotFoundException("Assessment not found on this branch."));
        accessControl.requireVisibleAssessment(assessment, permissionCode);
        return assessment;
    }

    AssessmentVersion workingVersion(Assessment assessment) {
        AssessmentVersion latest = versionRepository
                .findFirstByAssessmentIdOrderByVersionNumberDesc(assessment.getId()).orElse(null);
        if (latest == null) {
            return newDraft(assessment, null);
        }
        if (latest.getStatus() == AssessmentVersionStatus.DRAFT) {
            return latest;
        }
        if (latest.getStatus() == AssessmentVersionStatus.VALIDATED) {
            latest.setStatus(AssessmentVersionStatus.DRAFT);
            latest.setValidatedAt(null);
            return versionRepository.save(latest);
        }
        AssessmentVersion published = versionRepository
                .findFirstByAssessmentIdAndStatusOrderByVersionNumberDesc(
                        assessment.getId(), AssessmentVersionStatus.PUBLISHED)
                .orElse(latest);
        if (published != null) {
            throw new ConflictException(
                    "Published assessment versions are immutable. Create a correction version with a reason first.");
        }
        return newDraft(assessment, null);
    }

    private AssessmentVersion newDraft(Assessment assessment, AssessmentVersion source) {
        int next = versionRepository.findMaxVersionNumber(assessment.getId()) + 1;
        AssessmentVersion version = AssessmentVersion.builder()
                .assessment(assessment)
                .versionNumber(next)
                .status(AssessmentVersionStatus.DRAFT)
                .createdBy(access.currentActor())
                .build();
        version = versionRepository.save(version);
        if (source != null) {
            copyVersion(assessment, source, version);
        }
        return version;
    }

    private void copyVersion(Assessment assessment, AssessmentVersion source,
                             AssessmentVersion target) {
        List<AssessmentSession> originals = sessionRepository.findDetailedByVersionId(source.getId());
        for (AssessmentSession origin : originals) {
            AssessmentSession copy = AssessmentSession.builder()
                    .version(target)
                    .subject(origin.getSubject())
                    .assessmentDate(origin.getAssessmentDate())
                    .startTime(origin.getStartTime())
                    .endTime(origin.getEndTime())
                    .venue(origin.getVenue())
                    .status(origin.getStatus())
                    .notes(origin.getNotes())
                    .statusReason(origin.getStatusReason())
                    .statusChangedBy(origin.getStatusChangedBy())
                    .statusChangedAt(origin.getStatusChangedAt())
                    .build();
            AssessmentSession saved = sessionRepository.save(copy);
            for (AssessmentSessionClass link : origin.getClassSections()) {
                sessionClassRepository.save(AssessmentSessionClass.builder()
                        .session(saved)
                        .classSection(link.getClassSection())
                        .assessmentConfig(link.getAssessmentConfig())
                        .deliveryModeSnapshot(link.getDeliveryModeSnapshot())
                        .aggregationPolicySnapshot(link.getAggregationPolicySnapshot())
                        .build());
            }
            for (AssessmentCandidate candidate : origin.getCandidates()) {
                if (Boolean.TRUE.equals(candidate.getIncluded())) {
                    candidateRepository.save(AssessmentCandidate.builder()
                            .session(saved)
                            .studentProfile(candidate.getStudentProfile())
                            .source(candidate.getSource())
                            .included(true)
                            .build());
                }
            }
            for (AssessmentInvigilator invigilator : origin.getInvigilators()) {
                invigilatorRepository.save(AssessmentInvigilator.builder()
                        .session(saved)
                        .user(invigilator.getUser())
                        .invigilatorRole(invigilator.getInvigilatorRole())
                        .build());
            }
        }
        if (paperService != null) {
            paperService.copyDraft(source.getId(), target.getId(), assessment.getOrganization().getId());
        }
    }

    private void replaceClassSections(Assessment assessment, List<UUID> classSectionIds,
                                     String permissionCode) {
        if (classSectionIds == null || classSectionIds.isEmpty()) {
            throw new IllegalArgumentException("At least one class section is required for an assessment.");
        }
        List<ClassSection> sections = new ArrayList<>();
        AssessmentAccessService.SectionScope scope = accessControl.scope(permissionCode);
        for (UUID id : classSectionIds.stream().distinct().toList()) {
            if (!scope.allows(id)) {
                throw new ResourceNotFoundException("Class section not found on this branch.");
            }
            ClassSection section = access.classSection(id);
            if (section.getAcademicSession() != null
                    && !assessment.getAcademicSession().getId()
                    .equals(section.getAcademicSession().getId())) {
                throw new IllegalArgumentException(
                        "Every class section must belong to the assessment's academic session.");
            }
            sections.add(section);
        }
        classSectionRepository.deleteByAssessmentId(assessment.getId());
        classSectionRepository.flush();
        for (ClassSection section : sections) {
            classSectionRepository.save(AssessmentClassSection.builder()
                    .assessment(assessment)
                    .classSection(section)
                    .build());
        }
    }

    private void requireSessionsWithinRange(Assessment assessment) {
        for (AssessmentVersion version :
                versionRepository.findByAssessmentIdOrderByVersionNumberDesc(assessment.getId())) {
            for (AssessmentSession session :
                    sessionRepository.findByVersionIdOrderByAssessmentDateAscStartTimeAsc(
                            version.getId())) {
                if (session.getAssessmentDate().isBefore(assessment.getStartDate())
                        || session.getAssessmentDate().isAfter(assessment.getEndDate())) {
                    throw new ConflictException("One or more existing sessions fall outside the new "
                            + "assessment date range. Update those sessions first.");
                }
            }
        }
    }

    private void requireTermInSession(UUID academicSessionId,
                                      com.empuci.school_mgt_system.modules.academic.entity.Term term) {
        if (term.getAcademicSession() == null
                || !academicSessionId.equals(term.getAcademicSession().getId())) {
            throw new IllegalArgumentException("The selected term does not belong to the academic session.");
        }
    }

    private void requireEditable(AssessmentVersion version) {
        requireEditable(version, "Only draft or validated versions can be changed.");
    }

    private void requireEditable(AssessmentVersion version, String message) {
        if (version.getStatus() != AssessmentVersionStatus.DRAFT
                && version.getStatus() != AssessmentVersionStatus.VALIDATED) {
            throw new ConflictException(message);
        }
    }

    private void recordChange(Assessment assessment, AssessmentVersion version, String type,
                              String details) {
        changeRepository.save(AssessmentChange.builder()
                .assessment(assessment)
                .version(version)
                .actor(access.currentActor())
                .changeType(type)
                .details(details)
                .build());
    }

    AssessmentSummaryResponse toSummary(Assessment assessment, List<AssessmentVersion> versions,
                                        List<AssessmentClassSection> classSections,
                                        AssessmentAccessService.SectionScope scope) {
        UUID active = versions.stream()
                .filter(v -> v.getStatus() == AssessmentVersionStatus.PUBLISHED)
                .map(AssessmentVersion::getId).findFirst().orElse(null);
        UUID draft = versions.stream()
                .filter(v -> v.getStatus() == AssessmentVersionStatus.DRAFT)
                .map(AssessmentVersion::getId).findFirst().orElse(null);
        Set<UUID> visibleSectionIds = accessControl.visibleAssessmentSectionIds(assessment, scope);
        return new AssessmentSummaryResponse(
                assessment.getId(),
                assessment.getName(),
                assessment.getAssessmentType().name(),
                assessment.getDescription(),
                assessment.getOrganization().getId(),
                assessment.getBranch().getId(),
                assessment.getAcademicSession().getId(),
                assessment.getAcademicSession().getName(),
                assessment.getTerm().getId(),
                assessment.getTerm().getName(),
                assessment.getStartDate(),
                assessment.getEndDate(),
                assessment.getIsActive(),
                active,
                draft,
                versions.size(),
                classSections.stream()
                        .filter(link -> visibleSectionIds.contains(link.getClassSection().getId()))
                        .map(link -> new ClassSectionRefResponse(
                                link.getClassSection().getId(), link.getClassSection().getName()))
                        .toList(),
                assessment.getCreatedAt());
    }

    AssessmentVersionResponse toVersionResponse(AssessmentVersion version) {
        return toVersionResponse(version, null);
    }

    AssessmentVersionResponse toVersionResponse(
            AssessmentVersion version, AssessmentAccessService.SectionScope scope) {
        int sessionCount = scope != null && scope.subjectTeacherScoped()
                ? (int) sessionRepository.findDetailedByVersionId(version.getId()).stream()
                        .filter(session -> accessControl.isVisibleSession(session, scope))
                        .count()
                : (int) sessionRepository.countByVersionId(version.getId());
        return new AssessmentVersionResponse(
                version.getId(),
                version.getVersionNumber(),
                version.getStatus().name(),
                version.getValidatedAt(),
                version.getPublishedAt(),
                version.getPublishedBy() == null ? null : version.getPublishedBy().getId(),
                ScheduleAccessService.displayName(version.getPublishedBy()),
                version.getSupersededAt(),
                version.getCreatedAt(),
                sessionCount);
    }

    AssessmentVersionDetailResponse versionDetail(AssessmentVersion version) {
        return versionDetail(version, null);
    }

    AssessmentVersionDetailResponse versionDetail(
            AssessmentVersion version, AssessmentAccessService.SectionScope scope) {
        List<AssessmentSession> sessions =
                sessionRepository.findDetailedByVersionId(version.getId());
        return new AssessmentVersionDetailResponse(
                toVersionResponse(version, scope),
                sessions.stream()
                        .filter(session -> scope == null || accessControl.isVisibleSession(session, scope))
                        .map(session -> AssessmentSessionService.toResponse(session, scope))
                        .toList(),
                paperService == null ? null : paperService.snapshotSummary(version.getId()));
    }

    private boolean hasVisibleSessions(
            AssessmentVersion version, AssessmentAccessService.SectionScope scope) {
        return scope == null || !scope.subjectTeacherScoped()
                || sessionRepository.findDetailedByVersionId(version.getId()).stream()
                        .anyMatch(session -> accessControl.isVisibleSession(session, scope));
    }
}
