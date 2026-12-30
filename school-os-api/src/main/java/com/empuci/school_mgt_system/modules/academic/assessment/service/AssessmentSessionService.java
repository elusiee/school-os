package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentSessionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.BulkAssessmentSessionsRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentSessionStatusChangeRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentInvigilatorResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionChangeHistoryResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionComponentMappingResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.ClassSectionRefResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionChangeHistory;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionChangeHistoryRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleRules;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.exception.SubscriptionInactiveException;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AssessmentSessionService {

    private final AssessmentService assessmentService;
    private final AssessmentVersionRepository versionRepository;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentSessionClassRepository sessionClassRepository;
    private final AssessmentConfigRepository configRepository;
    private final AssessmentValidationService validationService;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final AssessmentAccessService accessControl;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;
    private final AssessmentSessionChangeHistoryRepository changeHistoryRepository;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public List<AssessmentSessionResponse> list(UUID assessmentId, UUID versionId) {
        Assessment assessment = assessmentService.requireAssessment(assessmentId);
        AssessmentVersion version = versionId == null
                ? defaultVersion(assessment)
                : versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        AssessmentAccessService.SectionScope scope =
                accessControl.scope(AssessmentAccessService.VIEW_PERMISSION);
        return sessionRepository.findDetailedByVersionId(version.getId()).stream()
                .filter(session -> accessControl.isVisibleSession(session, scope))
                .map(session -> toResponse(session, scope)).toList();
    }

    @Transactional
    public AssessmentSessionResponse create(UUID assessmentId, AssessmentSessionRequest request) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        requireTargetSections(request.classSectionIds());
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = build(version, request);
        session = sessionRepository.save(session);
        validationService.assertDraftValid(assessment, version);
        audit.record(access.currentActor(), "CREATE", "ASSESSMENT_SESSION", session.getId(),
                "Assessment session added: " + assessment.getName());
        return toResponse(loadDetailed(session.getId()));
    }

    @Transactional
    public List<AssessmentSessionResponse> bulkCreate(UUID assessmentId,
                                                      BulkAssessmentSessionsRequest request) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        for (AssessmentSessionRequest sessionRequest : request.sessions()) {
            requireTargetSections(sessionRequest.classSectionIds());
        }
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        List<AssessmentSession> saved = new ArrayList<>();
        for (AssessmentSessionRequest sessionRequest : request.sessions()) {
            saved.add(sessionRepository.save(build(version, sessionRequest)));
        }
        validationService.assertDraftValid(assessment, version);
        audit.record(access.currentActor(), "BULK_CREATE", "ASSESSMENT_SESSION", null,
                saved.size() + " sessions added to " + assessment.getName() + ".");
        return saved.stream()
                .map(session -> toResponse(loadDetailed(session.getId())))
                .toList();
    }

    @Transactional
    public AssessmentSessionResponse update(UUID assessmentId, UUID sessionId,
                                            AssessmentSessionRequest request) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = sessionRepository.findByIdAndVersionId(sessionId, version.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment session not found in the current draft."));

        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope("ASSESSMENT_UPDATE"));
        requireTargetSections(request.classSectionIds());
        Subject subject = access.subject(request.subjectId());
        Map<UUID, ComponentBinding> componentConfigs =
                existingComponentConfigsForUpdate(assessment, subject, session, request);
        session.setSubject(subject);
        session.setAssessmentDate(request.assessmentDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        if (request.checkInOpensMinutesBefore() != null) {
            session.setCheckInOpensMinutesBefore(request.checkInOpensMinutesBefore());
        }
        if (request.lateCheckInMinutesAfter() != null) {
            session.setLateCheckInMinutesAfter(request.lateCheckInMinutesAfter());
        }
        session.setVenue(request.venueId() == null ? null : access.venue(request.venueId()));
        session.setNotes(request.notes());
        replaceClasses(session, request.classSectionIds(), componentConfigs);

        validationService.assertDraftValid(assessment, version);
        AssessmentSession saved = sessionRepository.save(session);
        audit.record(access.currentActor(), "UPDATE", "ASSESSMENT_SESSION", saved.getId(),
                "Assessment session updated: " + assessment.getName());
        return toResponse(loadDetailed(saved.getId()));
    }

    @Transactional
    public void delete(UUID assessmentId, UUID sessionId) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = sessionRepository.findByIdAndVersionId(sessionId, version.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment session not found in the current draft."));
        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope("ASSESSMENT_UPDATE"));
        sessionRepository.delete(session);
        audit.record(access.currentActor(), "DELETE", "ASSESSMENT_SESSION", sessionId,
                "Assessment session removed: " + assessment.getName());
    }

    @Transactional
    public AssessmentSessionResponse changePublishedSession(
            UUID assessmentId, UUID sessionId, AssessmentSessionStatusChangeRequest request) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_PUBLISH");
        AssessmentSession session = sessionRepository.findDetailedById(sessionId)
                .filter(value -> value.getVersion() != null
                        && value.getVersion().getAssessment().getId().equals(assessmentId)
                        && value.getVersion().getStatus()
                        == com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Published assessment session not found."));
        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope("ASSESSMENT_PUBLISH"));
        if (request.status() == null || request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("A new status and a reason are required.");
        }
        if (!request.assessmentDate().isBefore(assessment.getStartDate())
                && !request.assessmentDate().isAfter(assessment.getEndDate())) {
            if (!request.endTime().isAfter(request.startTime())) {
                throw new IllegalArgumentException("The session end time must be after its start time.");
            }
        } else {
            throw new IllegalArgumentException(
                    "The revised session date must remain inside the assessment date range.");
        }
        if (request.status() == AssessmentSessionStatus.POSTPONED
                && request.assessmentDate().equals(session.getAssessmentDate())
                && request.startTime().equals(session.getStartTime())
                && request.endTime().equals(session.getEndTime())) {
            throw new IllegalArgumentException("A postponed session needs a revised date or time.");
        }
        if (request.status() == session.getStatus()
                && request.assessmentDate().equals(session.getAssessmentDate())
                && request.startTime().equals(session.getStartTime())
                && request.endTime().equals(session.getEndTime())) {
            throw new IllegalArgumentException("The session status or schedule must actually change.");
        }
        AssessmentSessionChangeHistory history = new AssessmentSessionChangeHistory();
        history.setSessionId(session.getId());
        history.setPreviousStatus(session.getStatus().name());
        history.setNewStatus(request.status().name());
        history.setPreviousDate(session.getAssessmentDate());
        history.setPreviousStartTime(session.getStartTime());
        history.setPreviousEndTime(session.getEndTime());
        history.setNewDate(request.assessmentDate());
        history.setNewStartTime(request.startTime());
        history.setNewEndTime(request.endTime());
        history.setReason(request.reason().trim());
        history.setChangedBy(securityHelper.getAuthenticatedUserId());
        changeHistoryRepository.save(history);

        session.setStatus(request.status());
        session.setAssessmentDate(request.assessmentDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        session.setStatusReason(request.reason().trim());
        session.setStatusChangedBy(securityHelper.getAuthenticatedUserId());
        session.setStatusChangedAt(java.time.OffsetDateTime.now());
        var validation = validationService.validate(assessment, session.getVersion());
        if (!validation.valid()) {
            throw new ScheduleValidationException(
                    "The revised assessment session conflicts with the published schedule.",
                    validation.errors());
        }
        AssessmentSession saved = sessionRepository.save(session);
        audit.record(access.currentActor(), "SESSION_STATUS_CHANGED", "ASSESSMENT_SESSION", saved.getId(),
                request.status().name() + ": " + request.reason().trim());
        notifyPublishedSessionChange(assessment, saved, request.reason().trim());
        return toResponse(loadDetailed(saved.getId()));
    }

    @Transactional(readOnly = true)
    public List<AssessmentSessionChangeHistoryResponse> changeHistory(
            UUID assessmentId, UUID sessionId) {
        assessmentService.requireAssessment(assessmentId);
        AssessmentSession session = sessionRepository.findDetailedById(sessionId)
                .filter(value -> value.getVersion() != null
                        && value.getVersion().getAssessment().getId().equals(assessmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Assessment session not found."));
        accessControl.requireVisibleSession(session, "ASSESSMENT_VIEW");
        return changeHistoryRepository.findBySessionIdOrderByCreatedAtDesc(sessionId).stream()
                .map(history -> new AssessmentSessionChangeHistoryResponse(
                        history.getId(), history.getPreviousStatus(), history.getNewStatus(),
                        history.getPreviousDate(), history.getPreviousStartTime(),
                        history.getPreviousEndTime(), history.getNewDate(),
                        history.getNewStartTime(), history.getNewEndTime(),
                        history.getReason(), history.getChangedBy(), history.getCreatedAt()))
                .toList();
    }

    private void notifyPublishedSessionChange(Assessment assessment, AssessmentSession session, String reason) {
        Set<String> recipients = new LinkedHashSet<>();
        if (session.getInvigilators() != null) {
            session.getInvigilators().stream()
                    .map(AssessmentInvigilator::getUser)
                    .filter(Objects::nonNull)
                    .map(com.empuci.school_mgt_system.modules.identity.entity.User::getEmail)
                    .filter(email -> email != null && !email.isBlank())
                    .forEach(recipients::add);
        }
        if (session.getCandidates() != null) {
            for (AssessmentCandidate candidate : session.getCandidates()) {
                if (!Boolean.TRUE.equals(candidate.getIncluded())
                        || candidate.getStudentProfile() == null) continue;
                recipients.addAll(parentMappingRepository.findActiveParentEmailsForStudent(
                        candidate.getStudentProfile().getId(), assessment.getOrganization().getId()));
            }
        }
        if (recipients.isEmpty()) return;
        Map<String, Object> variables = Map.of(
                "assessmentName", assessment.getName(),
                "subjectName", session.getSubject().getName(),
                "status", session.getStatus().name(),
                "assessmentDate", session.getAssessmentDate().toString(),
                "startTime", session.getStartTime().toString(),
                "endTime", session.getEndTime().toString(),
                "reason", reason);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Assessment change notifications require a transaction.");
        }
        UUID organizationId = assessment.getOrganization().getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (String recipient : recipients) {
                    try {
                        notificationService.sendEmailNotificationForOrganization(
                                new NotificationModel(recipient, EmailContext.ASSESSMENT_SESSION_CHANGED,
                                        null, variables), organizationId);
                    } catch (FeatureNotEntitledException | SubscriptionInactiveException exception) {
                        log.warn("Assessment session change notification could not be queued for organization {}.",
                                organizationId, exception);
                        break;
                    }
                }
            }
        });
    }

    private AssessmentVersion defaultVersion(Assessment assessment) {
        return versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(assessment.getId())
                .orElseThrow(() -> new ResourceNotFoundException("This assessment has no versions."));
    }

    /** Client-supplied section ids must be inside the caller's own resource scope. */
    private void requireTargetSections(java.util.List<UUID> sectionIds) {
        if (sectionIds == null || sectionIds.isEmpty()) return;
        AssessmentAccessService.SectionScope scope = accessControl.scopeAny("ASSESSMENT_UPDATE");
        for (UUID sectionId : sectionIds) {
            if (sectionId == null) {
                throw new IllegalArgumentException("Class section IDs cannot be null.");
            }
            if (!scope.allows(sectionId)) {
                throw new ResourceNotFoundException("Class section not found on this branch.");
            }
        }
    }

    private AssessmentSession build(AssessmentVersion version, AssessmentSessionRequest request) {
        Assessment assessment = version.getAssessment();
        Subject subject = access.subject(request.subjectId());
        Map<UUID, ComponentBinding> componentConfigs =
                resolveComponentConfigs(assessment, subject, request);
        AssessmentSession session = AssessmentSession.builder()
                .version(version)
                .subject(subject)
                .assessmentDate(request.assessmentDate())
                .startTime(request.startTime())
                .endTime(request.endTime())
                .checkInOpensMinutesBefore(request.checkInOpensMinutesBefore() == null
                        ? 30 : request.checkInOpensMinutesBefore())
                .lateCheckInMinutesAfter(request.lateCheckInMinutesAfter() == null
                        ? 15 : request.lateCheckInMinutesAfter())
                .venue(request.venueId() == null ? null : access.venue(request.venueId()))
                .notes(request.notes())
                .build();
        replaceClasses(session, request.classSectionIds(), componentConfigs);
        return session;
    }

    private Map<UUID, ComponentBinding> resolveComponentConfigs(
            Assessment assessment, Subject subject, AssessmentSessionRequest request) {
        Map<UUID, UUID> requested = request.assessmentConfigIdsByClassSectionId();
        if (requested == null || requested.isEmpty()) {
            return Map.of();
        }
        if (request.classSectionIds() == null
                || request.classSectionIds().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException(
                    "Component mappings require non-null session class section IDs.");
        }
        Set<UUID> requestedSections = Set.copyOf(request.classSectionIds());
        if (requested.entrySet().stream()
                .anyMatch(entry -> entry.getKey() == null || entry.getValue() == null)
                || !requestedSections.containsAll(requested.keySet())) {
            throw new IllegalArgumentException(
                    "Every component mapping must reference a session class section and configuration.");
        }

        Map<UUID, ComponentBinding> resolved = new LinkedHashMap<>();
        for (Map.Entry<UUID, UUID> entry : requested.entrySet()) {
            UUID sectionId = entry.getKey();
            UUID configId = entry.getValue();
            ClassSection section = access.classSection(sectionId);
            AssessmentConfig config = configRepository.findForUpdateById(configId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Assessment component not found."));
            requireCompatibleComponent(assessment, subject, section, config);
            requireComponentUpdateAccess(config);

            if (config.getDeliveryMode() == AssessmentDeliveryMode.CBT
                    && config.getAggregationPolicy() == AssessmentAggregationPolicy.SINGLE
                    && sessionClassRepository.countOtherAssessmentsForConfig(
                    configId, assessment.getId()) > 0) {
                throw new ConflictException(
                        "A SINGLE CBT component can be mapped to only one assessment activity.");
            }
            resolved.put(sectionId, new ComponentBinding(config, config.getDeliveryMode(),
                    config.getAggregationPolicy()));
        }
        return resolved;
    }

    private Map<UUID, ComponentBinding> existingComponentConfigsForUpdate(
            Assessment assessment, Subject subject, AssessmentSession session,
            AssessmentSessionRequest request) {
        if (request.assessmentConfigIdsByClassSectionId() != null) {
            return resolveComponentConfigs(assessment, subject, request);
        }
        if (session.getClassSections() == null || request.classSectionIds() == null) {
            return Map.of();
        }
        Set<UUID> retainedSections = Set.copyOf(request.classSectionIds());
        Map<UUID, ComponentBinding> retained = new LinkedHashMap<>();
        for (AssessmentSessionClass link : session.getClassSections()) {
            if (link.getAssessmentConfig() == null
                    || !retainedSections.contains(link.getClassSection().getId())) {
                continue;
            }
            requireCompatibleComponent(assessment, subject, link.getClassSection(),
                    link.getAssessmentConfig());
            retained.put(link.getClassSection().getId(), new ComponentBinding(
                    link.getAssessmentConfig(), link.getDeliveryModeSnapshot(),
                    link.getAggregationPolicySnapshot()));
        }
        return retained;
    }

    private void requireCompatibleComponent(Assessment assessment, Subject subject,
                                            ClassSection section, AssessmentConfig config) {
        boolean matches = config.getOrganization() != null
                && config.getBranch() != null
                && config.getAcademicSession() != null
                && config.getTerm() != null
                && config.getSubject() != null
                && config.getClasses() != null
                && assessment.getOrganization() != null
                && assessment.getBranch() != null
                && assessment.getAcademicSession() != null
                && assessment.getTerm() != null
                && section.getOrganization() != null
                && section.getBranch() != null
                && section.getAcademicSession() != null
                && section.getClasses() != null
                && Objects.equals(config.getOrganization().getId(), assessment.getOrganization().getId())
                && Objects.equals(config.getBranch().getId(), assessment.getBranch().getId())
                && Objects.equals(config.getAcademicSession().getId(),
                assessment.getAcademicSession().getId())
                && Objects.equals(config.getTerm().getId(), assessment.getTerm().getId())
                && Objects.equals(config.getSubject().getId(), subject.getId())
                && Objects.equals(config.getClasses().getId(), section.getClasses().getId())
                && Objects.equals(section.getOrganization().getId(), assessment.getOrganization().getId())
                && Objects.equals(section.getBranch().getId(), assessment.getBranch().getId())
                && Objects.equals(section.getAcademicSession().getId(),
                assessment.getAcademicSession().getId());
        if (!matches) {
            throw new ResourceNotFoundException(
                    "Assessment component does not match the session's school, branch, academic session, "
                            + "term, subject and class.");
        }
        if (!Boolean.TRUE.equals(config.getIsLocked())) {
            throw new ConflictException("Lock the assessment component before scheduling it.");
        }
    }

    private void requireComponentUpdateAccess(AssessmentConfig config) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        if (userId == null || !authorizationService.hasResourceAccess(
                userId,
                access.organizationId(),
                access.branchId(),
                "ASSESSMENT_CONFIG_UPDATE",
                ResourceType.ASSESSMENT_CONFIG,
                config.getId())) {
            throw new ResourceNotFoundException("Assessment component not found.");
        }
    }

    private void replaceClasses(AssessmentSession session, List<UUID> classSectionIds,
                                Map<UUID, ComponentBinding> componentConfigs) {
        if (session.getClassSections() == null) {
            session.setClassSections(new LinkedHashSet<>());
        }
        session.getClassSections().clear();
        if (session.getId() != null) {
            sessionRepository.saveAndFlush(session);
        }
        if (classSectionIds == null) {
            return;
        }
        for (UUID id : classSectionIds.stream().distinct().toList()) {
            ComponentBinding binding = componentConfigs.get(id);
            session.getClassSections().add(AssessmentSessionClass.builder()
                    .session(session)
                    .classSection(access.classSection(id))
                    .assessmentConfig(binding == null ? null : binding.config())
                    .deliveryModeSnapshot(binding == null
                            ? AssessmentDeliveryMode.PAPER : binding.deliveryMode())
                    .aggregationPolicySnapshot(binding == null
                            ? AssessmentAggregationPolicy.SINGLE : binding.aggregationPolicy())
                    .build());
        }
    }

    private AssessmentSession loadDetailed(UUID sessionId) {
        return sessionRepository.findDetailedById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment session not found."));
    }

    public static AssessmentSessionResponse toResponse(AssessmentSession session) {
        return toResponse(session, null);
    }

    /** A non-null scope hides section references and candidate counts from other sections. */
    public static AssessmentSessionResponse toResponse(
            AssessmentSession session, AssessmentAccessService.SectionScope scope) {
        AssessmentVersion version = session.getVersion();
        Assessment assessment = version == null ? null : version.getAssessment();
        UUID subjectId = session.getSubject() == null ? null : session.getSubject().getId();
        var visibleCandidates =
                AssessmentAccessService.filterCandidates(session.getCandidates(), scope, session);
        long candidates = visibleCandidates.stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded())).count();
        List<ClassSectionRefResponse> classes = session.getClassSections() == null
                ? List.of()
                : session.getClassSections().stream()
                .filter(link -> scope == null
                        || scope.allows(link.getClassSection().getId(), subjectId))
                .map(link -> new ClassSectionRefResponse(
                        link.getClassSection().getId(), link.getClassSection().getName()))
                .toList();
        List<AssessmentSessionComponentMappingResponse> componentMappings =
                session.getClassSections() == null
                        ? List.of()
                        : session.getClassSections().stream()
                        .filter(link -> scope == null
                                || scope.allows(link.getClassSection().getId(), subjectId))
                        .map(link -> new AssessmentSessionComponentMappingResponse(
                                link.getClassSection().getId(),
                                link.getAssessmentConfig() == null
                                        ? null : link.getAssessmentConfig().getId(),
                                link.getAssessmentConfig() == null
                                        ? null : link.getAssessmentConfig().getName(),
                                link.getDeliveryModeSnapshot(),
                                link.getAggregationPolicySnapshot()))
                        .toList();
        List<AssessmentInvigilatorResponse> invigilators = session.getInvigilators() == null
                ? List.of()
                : session.getInvigilators().stream()
                .map(AssessmentSessionService::toInvigilatorResponse)
                .toList();
        return new AssessmentSessionResponse(
                session.getId(),
                assessment == null ? null : assessment.getName(),
                assessment == null ? null : assessment.getAssessmentType().name(),
                session.getSubject().getId(),
                session.getSubject().getName(),
                session.getSubject().getCode(),
                session.getAssessmentDate(),
                session.getStartTime(),
                session.getEndTime(),
                ScheduleRules.durationMinutes(session.getStartTime(), session.getEndTime()),
                session.getVenue() == null ? null : session.getVenue().getId(),
                session.getVenue() == null ? null : session.getVenue().getName(),
                session.getStatus().name(),
                session.getNotes(),
                classes,
                componentMappings,
                candidates,
                invigilators,
                session.getStatusReason(),
                session.getStatusChangedAt(),
                session.getCheckInOpensMinutesBefore(),
                session.getLateCheckInMinutesAfter());
    }

    public static AssessmentInvigilatorResponse toInvigilatorResponse(AssessmentInvigilator invigilator) {
        return new AssessmentInvigilatorResponse(
                invigilator.getId(),
                invigilator.getUser().getId(),
                ScheduleAccessService.displayName(invigilator.getUser()),
                invigilator.getInvigilatorRole().name());
    }

    private record ComponentBinding(
            AssessmentConfig config,
            AssessmentDeliveryMode deliveryMode,
            AssessmentAggregationPolicy aggregationPolicy) {
    }
}
