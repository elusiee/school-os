package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.dto.request.DismissalTimeWindowRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateDismissalPolicyUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ManualStudentDepartureRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ParentDismissalUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.SchoolDismissalUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalConfirmRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalReinstatementRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalSuspensionRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.DismissalTimeWindowResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.EligibleDismissalClassResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDismissalPolicyResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentDismissalStateResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalConfirmationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalDecisionResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalHistoryResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalPreviewResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalStateResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentDismissalSuspensionResponse;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.entity.GateDismissalPolicyClass;
import com.empuci.school_mgt_system.modules.gate.entity.GateDismissalPolicyWindow;
import com.empuci.school_mgt_system.modules.gate.entity.GateEvent;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecision;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecisionHistory;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecisionWindow;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalSuspension;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionSource;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionStatus;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalHistoryAction;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyClassRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateLocationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionHistoryRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalSuspensionRepository;
import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator.Decision;
import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator.Evaluation;
import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator.Policy;
import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator.Suspension;
import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator.TimeWindow;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StudentDismissalService {

    private static final int MAX_POLICY_CLASSES = 100;
    private static final int MAX_WINDOWS = 64;

    private final StudentDismissalPolicyEvaluator evaluator;
    private final GatePolicyEvaluator gatePolicyEvaluator;
    private final StudentIdCardService studentIdCardService;
    private final StudentProfileRepository studentProfileRepository;
    private final StudentDismissalAuthorizationRepository authorizationRepository;
    private final StudentDismissalDecisionRepository decisionRepository;
    private final StudentDismissalDecisionWindowRepository decisionWindowRepository;
    private final StudentDismissalDecisionHistoryRepository historyRepository;
    private final StudentDismissalSuspensionRepository suspensionRepository;
    private final GateConfigurationRepository gateConfigurationRepository;
    private final GateDismissalPolicyWindowRepository policyWindowRepository;
    private final GateDismissalPolicyClassRepository policyClassRepository;
    private final GateEventRepository gateEventRepository;
    private final GateLocationRepository gateLocationRepository;
    private final BranchRepository branchRepository;
    private final ClassesRepository classesRepository;
    private final UserRepository userRepository;
    private final ParentPortalAccessService parentPortalAccessService;
    private final AssetService assetService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public GateDismissalPolicyResponse policy(UUID branchId) {
        Branch branch = requireBranch(branchId);
        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(branch.getId(), organizationId())
                .orElse(null);
        return toPolicyResponse(branch, configuration);
    }

    @Transactional
    public GateDismissalPolicyResponse updatePolicy(
            UUID branchId, GateDismissalPolicyUpdateRequest request, UUID actorId) {
        validateBranchContext(branchId);
        Branch branch = requireBranch(branchId);
        GateConfiguration configuration = lockOrCreateConfiguration(branch);
        Map<String, Object> beforePolicy = policyAuditSnapshot(configuration);
        List<TimeWindow> windows = requestWindows(request.windows(), true);
        Set<UUID> classIds = request.eligibleClassIds() == null
                ? Set.of()
                : Set.copyOf(request.eligibleClassIds());
        if (classIds.size() > MAX_POLICY_CLASSES) {
            throw badRequest("No more than " + MAX_POLICY_CLASSES + " eligible classes may be configured.");
        }
        for (UUID classId : classIds) {
            classesRepository.findByIdAndOrganizationId(classId, organizationId())
                    .filter(classes -> Boolean.TRUE.equals(classes.getIsActive()))
                    .orElseThrow(() -> badRequest("Every eligible class must be active and belong to this school."));
        }

        configuration.setSelfDismissalEnabled(request.selfDismissalEnabled());
        configuration.setParentSelfDismissalManagementEnabled(request.parentManagementEnabled());
        configuration.setSchoolSelfDismissalManagementEnabled(request.schoolManagementEnabled());
        configuration.setSelfDismissalMinimumAge(request.minimumAge() == null ? null : request.minimumAge().shortValue());
        configuration.setSelfDismissalMaximumAge(request.maximumAge() == null ? null : request.maximumAge().shortValue());
        gateConfigurationRepository.saveAndFlush(configuration);

        List<GateDismissalPolicyWindow> oldWindows =
                policyWindowRepository.findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(configuration.getId());
        // Flush replaced rows first because the exclusion and unique constraints are immediate.
        policyWindowRepository.deleteAll(oldWindows);
        policyWindowRepository.flush();
        policyWindowRepository.saveAll(windows.stream()
                .map(window -> GateDismissalPolicyWindow.builder()
                        .gateConfiguration(configuration)
                        .dayOfWeek(window.dayOfWeek().getValue())
                        .startTime(window.startInclusive())
                        .endTime(window.endExclusive())
                        .build())
                .toList());

        List<GateDismissalPolicyClass> oldClasses =
                policyClassRepository.findAllByGateConfigurationId(configuration.getId());
        policyClassRepository.deleteAll(oldClasses);
        policyClassRepository.flush();
        policyClassRepository.saveAll(classIds.stream()
                .map(classId -> GateDismissalPolicyClass.builder()
                        .organizationId(organizationId())
                        .gateConfiguration(configuration)
                        .classes(classesRepository.getReferenceById(classId))
                        .build())
                .toList());

        User actor = requireActor(actorId);
        auditService.record(actor, branchId, "GATE_STUDENT_DISMISSAL_POLICY_UPDATED",
                "GATE_CONFIGURATION", configuration.getId(),
                "before=" + beforePolicy + "; after=" + policyAuditSnapshot(configuration));
        return toPolicyResponse(branch, configuration);
    }

    @Transactional(readOnly = true)
    public ParentDismissalStateResponse parentState(UUID studentId, UUID parentUserId) {
        StudentProfile student = requireLinkedStudent(studentId, parentUserId, false);
        StudentDismissalAuthorization authorization = authorizationRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileId(
                        organizationId(), student.getBranch().getId(), student.getId())
                .orElse(null);
        Evaluation evaluation = evaluate(student, authorization, Instant.now());
        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(student.getBranch().getId(), organizationId())
                .orElse(null);
        return new ParentDismissalStateResponse(
                student.getId(),
                studentName(student),
                classSectionName(student),
                toPolicyResponse(student.getBranch(), configuration),
                decisionResponse(authorization, StudentDismissalDecisionSource.PARENT),
                decisionResponse(authorization, StudentDismissalDecisionSource.SCHOOL),
                suspensionResponse(authorization),
                evaluation,
                historyResponses(authorization));
    }

    @Transactional
    public ParentDismissalStateResponse updateParentDecision(
            UUID studentId, ParentDismissalUpdateRequest request, UUID parentUserId) {
        StudentProfile student = requireLinkedStudent(studentId, parentUserId, true);
        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(student.getBranch().getId(), organizationId())
                .orElse(null);
        if (configuration == null
                || (Boolean.TRUE.equals(request.enabled())
                && !Boolean.TRUE.equals(configuration.getParentSelfDismissalManagementEnabled()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The school has not enabled parent dismissal permissions.");
        }
        List<TimeWindow> windows = requestWindows(request.windows(), Boolean.TRUE.equals(request.enabled()));
        StudentDismissalAuthorization authorization = lockOrCreateAuthorization(student);
        StudentDismissalDecision before = decisionRepository
                .findByAuthorizationIdAndDecisionSource(authorization.getId(), StudentDismissalDecisionSource.PARENT)
                .orElse(null);
        Map<String, Object> beforeState = decisionSnapshot(before);
        StudentDismissalDecision decision = before == null
                ? StudentDismissalDecision.builder()
                        .authorization(authorization)
                        .organizationId(organizationId())
                        .decisionSource(StudentDismissalDecisionSource.PARENT)
                        .build()
                : before;
        decision.setDecisionStatus(Boolean.TRUE.equals(request.enabled())
                ? StudentDismissalDecisionStatus.ENABLED
                : StudentDismissalDecisionStatus.DISABLED);
        decision.setEffectiveStartDate(request.effectiveStartDate());
        decision.setEffectiveEndDate(request.effectiveEndDate());
        decision.setDecidedBy(requireActor(parentUserId));
        decision.setReason(Boolean.TRUE.equals(request.enabled())
                ? "Parent enabled independent dismissal."
                : "Parent disabled independent dismissal.");
        decisionRepository.saveAndFlush(decision);
        replaceDecisionWindows(decision, windows);
        Map<String, Object> afterState = decisionSnapshot(decision);
        StudentDismissalHistoryAction action = Boolean.TRUE.equals(request.enabled())
                ? StudentDismissalHistoryAction.PARENT_ENABLED
                : StudentDismissalHistoryAction.PARENT_DISABLED;
        appendHistory(authorization, StudentDismissalDecisionSource.PARENT, action, parentUserId,
                decision.getReason(), beforeState, afterState);
        return parentState(studentId, parentUserId);
    }

    @Transactional(readOnly = true)
    public StudentDismissalStateResponse state(UUID studentId) {
        StudentProfile student = requireActiveBranchStudent(studentId, false);
        StudentDismissalAuthorization authorization = authorizationRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileId(
                        organizationId(), student.getBranch().getId(), student.getId())
                .orElse(null);
        return stateResponse(student, authorization);
    }

    @Transactional
    public StudentDismissalStateResponse updateSchoolDecision(
            UUID studentId, SchoolDismissalUpdateRequest request, UUID actorId) {
        StudentProfile student = requireActiveBranchStudent(studentId, true);
        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(student.getBranch().getId(), organizationId())
                .orElse(null);
        if (configuration == null
                || (request.status() == StudentDismissalDecisionStatus.ENABLED
                && !Boolean.TRUE.equals(configuration.getSchoolSelfDismissalManagementEnabled()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "School-issued student dismissal permissions are disabled by branch policy.");
        }
        List<TimeWindow> windows = requestWindows(
                request.windows(), request.status() == StudentDismissalDecisionStatus.ENABLED);
        StudentDismissalAuthorization authorization = lockOrCreateAuthorization(student);
        StudentDismissalDecision before = decisionRepository
                .findByAuthorizationIdAndDecisionSource(authorization.getId(), StudentDismissalDecisionSource.SCHOOL)
                .orElse(null);
        Map<String, Object> beforeState = decisionSnapshot(before);
        StudentDismissalDecision decision = before == null
                ? StudentDismissalDecision.builder()
                        .authorization(authorization)
                        .organizationId(organizationId())
                        .decisionSource(StudentDismissalDecisionSource.SCHOOL)
                        .build()
                : before;
        decision.setDecisionStatus(request.status());
        decision.setEffectiveStartDate(request.effectiveStartDate());
        decision.setEffectiveEndDate(request.effectiveEndDate());
        decision.setDecidedBy(requireActor(actorId));
        decision.setReason(request.reason().trim());
        decisionRepository.saveAndFlush(decision);
        replaceDecisionWindows(decision, windows);
        Map<String, Object> afterState = decisionSnapshot(decision);
        StudentDismissalHistoryAction action = switch (request.status()) {
            case ENABLED -> StudentDismissalHistoryAction.SCHOOL_GRANTED;
            case DISABLED -> StudentDismissalHistoryAction.SCHOOL_DISABLED;
            case REVOKED -> StudentDismissalHistoryAction.SCHOOL_REVOKED;
        };
        appendHistory(authorization, StudentDismissalDecisionSource.SCHOOL, action, actorId,
                request.reason().trim(), beforeState, afterState);
        return stateResponse(student, authorization);
    }

    @Transactional
    public StudentDismissalStateResponse suspend(
            UUID studentId, StudentDismissalSuspensionRequest request, UUID actorId) {
        StudentProfile student = requireActiveBranchStudent(studentId, true);
        validateSuspendedThrough(request.suspendedThrough(), student.getBranch());
        StudentDismissalAuthorization authorization = lockOrCreateAuthorization(student);
        StudentDismissalSuspension active = suspensionRepository
                .findFirstByAuthorizationIdAndStatusOrderBySuspendedAtDesc(
                        authorization.getId(), StudentDismissalSuspension.Status.SUSPENDED)
                .orElse(null);
        LocalDate branchDate = LocalDate.now(zoneFor(student.getBranch()));
        if (active != null && active.getSuspendedThrough() != null
                && active.getSuspendedThrough().isBefore(branchDate)) {
            Map<String, Object> beforeExpiration = suspensionSnapshot(active);
            active.setStatus(StudentDismissalSuspension.Status.EXPIRED);
            suspensionRepository.saveAndFlush(active);
            appendHistory(authorization, StudentDismissalDecisionSource.SCHOOL,
                    StudentDismissalHistoryAction.SUSPENSION_EXPIRED, actorId,
                    "Suspension expired on " + active.getSuspendedThrough(),
                    beforeExpiration, suspensionSnapshot(active));
            active = null;
        }
        if (active != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Independent dismissal is already suspended.");
        }
        User actor = requireActor(actorId);
        StudentDismissalSuspension suspension = StudentDismissalSuspension.builder()
                .organizationId(organizationId())
                .authorization(authorization)
                .suspendedBy(actor)
                .suspensionReason(request.reason().trim())
                .suspendedThrough(request.suspendedThrough())
                .status(StudentDismissalSuspension.Status.SUSPENDED)
                .build();
        suspensionRepository.saveAndFlush(suspension);
        appendHistory(authorization, StudentDismissalDecisionSource.SCHOOL,
                StudentDismissalHistoryAction.SUSPENDED, actorId, request.reason().trim(),
                Map.of(), suspensionSnapshot(suspension));
        return stateResponse(student, authorization);
    }

    @Transactional
    public StudentDismissalStateResponse reinstate(
            UUID studentId, StudentDismissalReinstatementRequest request, UUID actorId) {
        StudentProfile student = requireActiveBranchStudent(studentId, true);
        StudentDismissalAuthorization authorization = lockOrCreateAuthorization(student);
        StudentDismissalSuspension suspension = suspensionRepository
                .findFirstByAuthorizationIdAndStatusOrderBySuspendedAtDesc(
                        authorization.getId(), StudentDismissalSuspension.Status.SUSPENDED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "There is no active dismissal suspension to reinstate."));
        LocalDate branchDate = LocalDate.now(zoneFor(student.getBranch()));
        if (suspension.getSuspendedThrough() != null && suspension.getSuspendedThrough().isBefore(branchDate)) {
            Map<String, Object> beforeExpiration = suspensionSnapshot(suspension);
            suspension.setStatus(StudentDismissalSuspension.Status.EXPIRED);
            suspensionRepository.saveAndFlush(suspension);
            appendHistory(authorization, StudentDismissalDecisionSource.SCHOOL,
                    StudentDismissalHistoryAction.SUSPENSION_EXPIRED, actorId,
                    "Suspension expired on " + suspension.getSuspendedThrough(),
                    beforeExpiration, suspensionSnapshot(suspension));
            return stateResponse(student, authorization);
        }
        Map<String, Object> beforeState = suspensionSnapshot(suspension);
        suspension.setStatus(StudentDismissalSuspension.Status.REINSTATED);
        suspension.setReinstatedBy(requireActor(actorId));
        suspension.setReinstatedAt(Instant.now());
        suspension.setReinstatementReason(request.reason().trim());
        suspensionRepository.saveAndFlush(suspension);
        appendHistory(authorization, StudentDismissalDecisionSource.SCHOOL,
                StudentDismissalHistoryAction.REINSTATED, actorId, request.reason().trim(),
                beforeState, suspensionSnapshot(suspension));
        return stateResponse(student, authorization);
    }

    @Transactional(readOnly = true)
    public StudentDismissalPreviewResponse preview(String token) {
        UUID organizationId = organizationId();
        UUID branchId = branchId();
        if (token != null && token.matches("^GATE:[0-9A-Fa-f-]{36}$")) {
            UUID legacyStudentId;
            try {
                legacyStudentId = UUID.fromString(token.substring("GATE:".length()));
            } catch (IllegalArgumentException exception) {
                return invalidCardPreview();
            }
            StudentProfile legacyStudent = studentProfileRepository
                    .findByIdAndBranchIdAndOrganizationId(legacyStudentId, branchId, organizationId)
                    .filter(this::isActiveStudent)
                    .orElse(null);
            if (legacyStudent == null) {
                return invalidCardPreview();
            }
            boolean onCampus = isOnCampus(legacyStudent, Instant.now());
            return previewResponse(
                    legacyStudent,
                    0,
                    onCampus,
                    new Evaluation(false, StudentDismissalPolicyEvaluator.Code.STUDENT_CARD_REQUIRED,
                            "This legacy student lookup identifies the student only. An active student ID card is required to confirm independent departure."),
                    "LEGACY_STUDENT_LOOKUP");
        }
        var verified = studentIdCardService.findActiveCardToken(token, organizationId, branchId);
        if (verified.isEmpty()) {
            return invalidCardPreview();
        }
        StudentProfile student = verified.get().studentProfile();
        StudentDismissalAuthorization authorization = authorizationRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileId(
                        organizationId, branchId, student.getId())
                .orElse(null);
        Instant now = Instant.now();
        boolean onCampus = isOnCampus(student, now);
        GatePolicyEvaluator.Evaluation policyDecision =
                gatePolicyEvaluator.evaluate(student, now, null);
        Evaluation decision = toLegacyDismissalEvaluation(policyDecision);
        if (!onCampus) {
            decision = new Evaluation(false, StudentDismissalPolicyEvaluator.Code.NOT_ON_CAMPUS,
                    "The student is not currently recorded on campus.");
        }
        return previewResponse(student, verified.get().cardVersion(), onCampus, decision, "STUDENT_ID");
    }

    @Transactional
    public StudentDismissalConfirmationResponse confirmDeparture(
            StudentDismissalConfirmRequest request, UUID actorId) {
        UUID organizationId = organizationId();
        UUID branchId = branchId();
        GateConfiguration configuration = gateConfigurationRepository
                .findForUpdateByBranchIdAndOrganizationId(branchId, organizationId)
                .orElse(null);
        if (configuration != null && !Boolean.TRUE.equals(configuration.getActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Gate is inactive.");
        }
        UUID candidateStudentId = studentIdCardService.findActiveStudentIdForToken(
                        request.token(), organizationId, branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Student ID card is invalid or has been replaced."));
        StudentProfile student = studentProfileRepository.findForGateMovement(
                        candidateStudentId, branchId, organizationId)
                .filter(this::isActiveStudent)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Student is not eligible for Gate departure."));
        var verified = studentIdCardService.findActiveCardTokenForUpdate(
                        request.token(), organizationId, branchId)
                .filter(card -> card.studentProfile().getId().equals(student.getId()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Student ID card is invalid or has been replaced."));
        StudentDismissalAuthorization authorization = authorizationRepository.lockByScope(
                        organizationId, branchId, student.getId())
                .orElse(null);
        Instant eventTime = Instant.now();
        if (!isOnCampus(student, eventTime)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The student is not currently recorded on campus.");
        }
        GatePolicyEvaluator.Evaluation policyDecision =
                gatePolicyEvaluator.evaluate(student, eventTime, actorId);
        if (!policyDecision.allowIndependent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, policyDecision.explanation());
        }
        Evaluation decision = toLegacyDismissalEvaluation(policyDecision);

        return recordIndependentDeparture(
                student, authorization, request.gateLocationId(), actorId, GateEventMethod.QR,
                sanitizeNotes(request.notes()), eventTime, configuration, decision);
    }

    @Transactional
    public StudentDismissalConfirmationResponse confirmManualDeparture(
            ManualStudentDepartureRequest request, UUID actorId) {
        if (request == null || request.studentProfileId() == null
                || request.reason() == null || request.reason().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student and a departure reason are required.");
        }
        UUID organizationId = organizationId();
        UUID branchId = branchId();
        GateConfiguration configuration = gateConfigurationRepository
                .findForUpdateByBranchIdAndOrganizationId(branchId, organizationId)
                .orElse(null);
        if (configuration != null && !Boolean.TRUE.equals(configuration.getActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Gate is inactive.");
        }
        StudentProfile student = studentProfileRepository.findForGateMovement(
                        request.studentProfileId(), branchId, organizationId)
                .filter(this::isActiveStudent)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found."));
        StudentDismissalAuthorization authorization = authorizationRepository.lockByScope(
                        organizationId, branchId, student.getId())
                .orElse(null);
        Instant eventTime = Instant.now();
        if (!isOnCampus(student, eventTime)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The student is not currently recorded on campus.");
        }
        GatePolicyEvaluator.Evaluation policyDecision =
                gatePolicyEvaluator.evaluate(student, eventTime, actorId);
        if (!policyDecision.allowIndependent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, policyDecision.explanation());
        }
        Evaluation decision = toLegacyDismissalEvaluation(policyDecision);
        return recordIndependentDeparture(
                student, authorization, request.gateLocationId(), actorId, GateEventMethod.MANUAL,
                sanitizeNotes(request.reason()), eventTime, configuration, decision);
    }

    private StudentDismissalConfirmationResponse recordIndependentDeparture(
            StudentProfile student,
            StudentDismissalAuthorization authorization,
            UUID gateLocationId,
            UUID actorId,
            GateEventMethod method,
            String notes,
            Instant eventTime,
            GateConfiguration configuration,
            Evaluation decision) {
        UUID organizationId = organizationId();
        UUID branchId = branchId();
        Branch branch = student.getBranch();
        User actor = requireActor(actorId);
        GateEvent event = GateEvent.builder()
                .organization(student.getOrganization())
                .branch(branch)
                .studentProfile(student)
                .eventType(GateEventType.DEPARTURE)
                .eventTime(eventTime)
                .recordedAt(eventTime)
                .gateLocation(gateLocationId == null
                        ? null
                        : gateLocationRepository.findByIdAndBranchIdAndOrganizationId(
                                        gateLocationId, branchId, organizationId)
                                .orElseThrow(() -> new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "Gate location not found.")))
                .recordedByUser(actor)
                .method(method)
                .classification(classifyDeparture(configuration, eventTime.atZone(zoneFor(branch)).toLocalTime()))
                .notes(notes)
                .dismissalAuthorization(authorization)
                .dismissalDecisionCode(decision.code().name())
                .dismissalDecisionSnapshot(decisionSnapshot(authorization, decision, eventTime, branch))
                .build();
        GateEvent saved = gateEventRepository.saveAndFlush(event);
        try {
            String auditDetails = "outcome=SUCCESS; decision=" + decision.code().name();
            if (method == GateEventMethod.MANUAL) {
                auditDetails += "; method=MANUAL; reason=" + notes;
            }
            auditService.record(actor, branchId, "GATE_INDEPENDENT_DISMISSAL", "GATE_EVENT",
                    saved.getId(), auditDetails);
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Independent departure audit could not be committed; no departure was recorded.");
        }
        eventPublisher.publishEvent(new GateNotificationEvent(
                organizationId, branchId, student.getId(), studentName(student),
                GateEventType.DEPARTURE.name(), eventTime));
        return new StudentDismissalConfirmationResponse(true, saved.getId(), decision);
    }

    @Transactional(readOnly = true)
    public AssetService.AssetContent photo(UUID studentId) {
        StudentProfile student = requireActiveBranchStudent(studentId, false);
        if (student.getProfilePhotoAssetId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student photo not found.");
        }
        return assetService.studentPhotoContent(
                student.getProfilePhotoAssetId(), organizationId(), student.getBranch().getId());
    }

    private StudentDismissalStateResponse stateResponse(
            StudentProfile student, StudentDismissalAuthorization authorization) {
        return new StudentDismissalStateResponse(
                student.getId(),
                studentName(student),
                student.getAdmissionNumber(),
                student.getBranch().getId(),
                student.getBranch().getName(),
                className(student),
                classSectionName(student),
                photoUrl(student),
                decisionResponse(authorization, StudentDismissalDecisionSource.PARENT),
                decisionResponse(authorization, StudentDismissalDecisionSource.SCHOOL),
                suspensionResponse(authorization),
                evaluate(student, authorization, Instant.now()),
                historyResponses(authorization));
    }

    private StudentDismissalPreviewResponse previewResponse(
            StudentProfile student,
            int cardVersion,
            boolean onCampus,
            Evaluation decision,
            String qrType) {
        return new StudentDismissalPreviewResponse(
                qrType,
                student.getId(),
                studentName(student),
                student.getAdmissionNumber(),
                student.getBranch().getId(),
                student.getBranch().getName(),
                className(student),
                classSectionName(student),
                photoUrl(student),
                cardVersion,
                onCampus,
                decision);
    }

    private StudentDismissalPreviewResponse invalidCardPreview() {
        return StudentDismissalPreviewResponse.invalidCard(new Evaluation(
                false,
                StudentDismissalPolicyEvaluator.Code.INVALID_STUDENT,
                "Student ID card is invalid or has been replaced."));
    }

    private StudentDismissalHistoryResponse historyResponse(StudentDismissalDecisionHistory history) {
        return new StudentDismissalHistoryResponse(
                history.getId(),
                history.getDecisionSource().name(),
                history.getAction().name(),
                history.getActorUserId(),
                history.getReason(),
                history.getBeforeState(),
                history.getAfterState(),
                history.getRecordedAt());
    }

    private StudentDismissalDecisionResponse decisionResponse(
            StudentDismissalAuthorization authorization, StudentDismissalDecisionSource source) {
        if (authorization == null) {
            return null;
        }
        return decisionRepository.findByAuthorizationIdAndDecisionSource(authorization.getId(), source)
                .map(decision -> new StudentDismissalDecisionResponse(
                        source.name(),
                        decision.getDecisionStatus().name(),
                        decision.getEffectiveStartDate(),
                        decision.getEffectiveEndDate(),
                        decisionWindowRepository.findAllByDecisionIdOrderByDayOfWeekAscStartTimeAsc(decision.getId())
                                .stream()
                                .map(window -> new DismissalTimeWindowResponse(
                                        window.getDayOfWeek(), window.getStartTime(), window.getEndTime()))
                                .toList(),
                        decision.getReason(),
                        decision.getDecidedAt()))
                .orElse(null);
    }

    private StudentDismissalSuspensionResponse suspensionResponse(StudentDismissalAuthorization authorization) {
        if (authorization == null) {
            return null;
        }
        return suspensionRepository.findFirstByAuthorizationIdOrderBySuspendedAtDesc(authorization.getId())
                .map(suspension -> new StudentDismissalSuspensionResponse(
                        suspension.getId(),
                        suspension.getStatus().name(),
                        suspension.getSuspensionReason(),
                        suspension.getSuspendedBy() == null ? null : suspension.getSuspendedBy().getId(),
                        suspension.getSuspendedAt(),
                        suspension.getSuspendedThrough(),
                        suspension.getReinstatedBy() == null ? null : suspension.getReinstatedBy().getId(),
                        suspension.getReinstatedAt(),
                        suspension.getReinstatementReason()))
                .orElse(null);
    }

    private GateDismissalPolicyResponse toPolicyResponse(Branch branch, GateConfiguration configuration) {
        if (configuration == null) {
            return new GateDismissalPolicyResponse(
                    branch.getId(), branch.getName(), branch.getTimezone(),
                    true, false, false, false, null, null, Set.of(), List.of(), List.of());
        }
        List<GateDismissalPolicyClass> eligibleClasses =
                policyClassRepository.findAllByGateConfigurationId(configuration.getId());
        return new GateDismissalPolicyResponse(
                branch.getId(),
                branch.getName(),
                branch.getTimezone(),
                !Boolean.FALSE.equals(configuration.getPickupVerificationRequired()),
                Boolean.TRUE.equals(configuration.getSelfDismissalEnabled()) && Boolean.TRUE.equals(configuration.getActive()),
                Boolean.TRUE.equals(configuration.getParentSelfDismissalManagementEnabled()),
                Boolean.TRUE.equals(configuration.getSchoolSelfDismissalManagementEnabled()),
                configuration.getSelfDismissalMinimumAge() == null ? null : configuration.getSelfDismissalMinimumAge().intValue(),
                configuration.getSelfDismissalMaximumAge() == null ? null : configuration.getSelfDismissalMaximumAge().intValue(),
                eligibleClasses.stream()
                        .map(policyClass -> policyClass.getClasses().getId())
                        .collect(java.util.stream.Collectors.toUnmodifiableSet()),
                eligibleClasses.stream()
                        .map(policyClass -> new EligibleDismissalClassResponse(
                                policyClass.getClasses().getId(), policyClass.getClasses().getName()))
                        .toList(),
                policyWindowRepository.findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(configuration.getId())
                        .stream()
                        .map(window -> new DismissalTimeWindowResponse(
                                window.getDayOfWeek(), window.getStartTime(), window.getEndTime()))
                        .toList());
    }

    private Map<String, Object> policyAuditSnapshot(GateConfiguration configuration) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("selfDismissalEnabled", configuration.getSelfDismissalEnabled());
        snapshot.put("parentManagementEnabled", configuration.getParentSelfDismissalManagementEnabled());
        snapshot.put("schoolManagementEnabled", configuration.getSchoolSelfDismissalManagementEnabled());
        snapshot.put("minimumAge", configuration.getSelfDismissalMinimumAge());
        snapshot.put("maximumAge", configuration.getSelfDismissalMaximumAge());
        snapshot.put("eligibleClassIds", policyClassRepository.findAllByGateConfigurationId(configuration.getId())
                .stream().map(policyClass -> policyClass.getClasses().getId()).toList());
        snapshot.put("windows", policyWindowRepository
                .findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(configuration.getId()).stream()
                .map(window -> Map.of(
                        "dayOfWeek", window.getDayOfWeek(),
                        "startTime", window.getStartTime().toString(),
                        "endTime", window.getEndTime().toString()))
                .toList());
        return snapshot;
    }

    private List<StudentDismissalHistoryResponse> historyResponses(
            StudentDismissalAuthorization authorization) {
        return authorization == null
                ? List.of()
                : historyRepository.findAllByAuthorizationIdOrderByRecordedAtDesc(authorization.getId())
                        .stream().map(this::historyResponse).toList();
    }

    private Evaluation toLegacyDismissalEvaluation(GatePolicyEvaluator.Evaluation policyDecision) {
        if (policyDecision.allowIndependent()) {
            return new Evaluation(true,
                    StudentDismissalPolicyEvaluator.Code.ALLOWED_TO_LEAVE,
                    policyDecision.explanation());
        }
        if (policyDecision.restrictionMatched()) {
            return new Evaluation(false,
                    StudentDismissalPolicyEvaluator.Code.SCHOOL_RESTRICTION,
                    policyDecision.explanation());
        }
        if (policyDecision.pickupRequired()) {
            return new Evaluation(false,
                    StudentDismissalPolicyEvaluator.Code.PICKUP_REQUIRED,
                    policyDecision.explanation());
        }
        return new Evaluation(false,
                StudentDismissalPolicyEvaluator.Code.INVALID_EVALUATION_INPUT,
                policyDecision.explanation());
    }

    private Evaluation evaluate(
            StudentProfile student, StudentDismissalAuthorization authorization, Instant at) {
        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(student.getBranch().getId(), organizationId())
                .orElse(null);
        Policy policy = configuration == null
                ? null
                : new Policy(
                        Boolean.TRUE.equals(configuration.getSelfDismissalEnabled())
                                && Boolean.TRUE.equals(configuration.getActive()),
                        Boolean.TRUE.equals(configuration.getParentSelfDismissalManagementEnabled()),
                        Boolean.TRUE.equals(configuration.getSchoolSelfDismissalManagementEnabled()),
                        configuration.getSelfDismissalMinimumAge() == null
                                ? null : configuration.getSelfDismissalMinimumAge().intValue(),
                        configuration.getSelfDismissalMaximumAge() == null
                                ? null : configuration.getSelfDismissalMaximumAge().intValue(),
                        policyClassRepository.findAllByGateConfigurationId(configuration.getId()).stream()
                                .map(policyClass -> policyClass.getClasses().getId())
                                .collect(java.util.stream.Collectors.toUnmodifiableSet()),
                        policyWindowRepository.findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(configuration.getId())
                                .stream().map(window -> new TimeWindow(
                                        DayOfWeek.of(window.getDayOfWeek()),
                                        window.getStartTime(),
                                        window.getEndTime()))
                                .toList());
        if (authorization == null
                && configuration != null
                && Boolean.TRUE.equals(configuration.getActive())
                && Boolean.FALSE.equals(configuration.getPickupVerificationRequired())
                && !Boolean.TRUE.equals(configuration.getSelfDismissalEnabled())) {
            return new Evaluation(
                    true,
                    StudentDismissalPolicyEvaluator.Code.ALLOWED_TO_LEAVE,
                    "The branch does not require pickup verification; staff must still confirm and record departure.");
        }
        List<Decision> decisions = authorization == null
                ? List.of()
                : decisionRepository.findAllByAuthorizationId(authorization.getId()).stream()
                        .map(this::toEvaluatorDecision)
                        .toList();
        StudentDismissalSuspension suspension = authorization == null
                ? null
                : suspensionRepository.findFirstByAuthorizationIdAndStatusOrderBySuspendedAtDesc(
                        authorization.getId(), StudentDismissalSuspension.Status.SUSPENDED)
                        .orElse(null);
        return evaluator.evaluate(new StudentDismissalPolicyEvaluator.Input(
                student.getBranch().getTimezone(),
                at,
                isActiveStudent(student),
                student.getDateOfBirth(),
                student.getCurrentClassSection() == null
                        || student.getCurrentClassSection().getClasses() == null
                        ? null : student.getCurrentClassSection().getClasses().getId(),
                policy,
                decisions,
                suspension == null ? null : new Suspension(true, suspension.getSuspendedThrough())));
    }

    private Decision toEvaluatorDecision(StudentDismissalDecision decision) {
        return new Decision(
                decision.getDecisionSource(),
                decision.getDecisionStatus(),
                decision.getDecidedAt() == null ? Instant.EPOCH : decision.getDecidedAt(),
                decision.getEffectiveStartDate(),
                decision.getEffectiveEndDate(),
                decisionWindowRepository.findAllByDecisionIdOrderByDayOfWeekAscStartTimeAsc(decision.getId())
                        .stream()
                        .map(window -> new TimeWindow(
                                DayOfWeek.of(window.getDayOfWeek()), window.getStartTime(), window.getEndTime()))
                        .toList());
    }

    private StudentDismissalAuthorization lockOrCreateAuthorization(StudentProfile student) {
        return authorizationRepository.lockByScope(
                        organizationId(), student.getBranch().getId(), student.getId())
                .orElseGet(() -> {
                    StudentDismissalAuthorization created = StudentDismissalAuthorization.builder()
                            .organization(student.getOrganization())
                            .branch(student.getBranch())
                            .studentProfile(student)
                            .build();
                    authorizationRepository.saveAndFlush(created);
                    return authorizationRepository.lockByScope(
                                    organizationId(), student.getBranch().getId(), student.getId())
                            .orElseThrow(() -> new ResponseStatusException(
                                    HttpStatus.CONFLICT, "Dismissal authorization could not be created."));
                });
    }

    private void replaceDecisionWindows(StudentDismissalDecision decision, List<TimeWindow> windows) {
        decisionWindowRepository.deleteAll(
                decisionWindowRepository.findAllByDecisionIdOrderByDayOfWeekAscStartTimeAsc(decision.getId()));
        decisionWindowRepository.saveAll(windows.stream()
                .map(window -> StudentDismissalDecisionWindow.builder()
                        .decision(decision)
                        .dayOfWeek(window.dayOfWeek().getValue())
                        .startTime(window.startInclusive())
                        .endTime(window.endExclusive())
                        .build())
                .toList());
    }

    private void appendHistory(
            StudentDismissalAuthorization authorization,
            StudentDismissalDecisionSource source,
            StudentDismissalHistoryAction action,
            UUID actorId,
            String reason,
            Map<String, Object> beforeState,
            Map<String, Object> afterState) {
        historyRepository.saveAndFlush(StudentDismissalDecisionHistory.builder()
                .organizationId(organizationId())
                .authorization(authorization)
                .decisionSource(source)
                .action(action)
                .actorUserId(actorId)
                .reason(reason)
                .beforeState(beforeState == null || beforeState.isEmpty() ? null : beforeState)
                .afterState(afterState == null || afterState.isEmpty() ? Map.of("recorded", true) : afterState)
                .build());
    }

    private Map<String, Object> decisionSnapshot(StudentDismissalDecision decision) {
        if (decision == null) {
            return Map.of();
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("status", decision.getDecisionStatus().name());
        snapshot.put("effectiveStartDate", dateString(decision.getEffectiveStartDate()));
        snapshot.put("effectiveEndDate", dateString(decision.getEffectiveEndDate()));
        snapshot.put("reason", decision.getReason());
        snapshot.put("decidedAt", decision.getDecidedAt() == null ? null : decision.getDecidedAt().toString());
        snapshot.put("windows", decisionWindowRepository
                .findAllByDecisionIdOrderByDayOfWeekAscStartTimeAsc(decision.getId()).stream()
                .map(window -> Map.of(
                        "dayOfWeek", window.getDayOfWeek(),
                        "startTime", window.getStartTime().toString(),
                        "endTime", window.getEndTime().toString()))
                .toList());
        return snapshot;
    }

    private Map<String, Object> suspensionSnapshot(StudentDismissalSuspension suspension) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("status", suspension.getStatus().name());
        snapshot.put("reason", suspension.getSuspensionReason());
        snapshot.put("suspendedThrough", dateString(suspension.getSuspendedThrough()));
        snapshot.put("suspendedAt", suspension.getSuspendedAt() == null ? null : suspension.getSuspendedAt().toString());
        snapshot.put("reinstatedAt", suspension.getReinstatedAt() == null ? null : suspension.getReinstatedAt().toString());
        snapshot.put("reinstatementReason", suspension.getReinstatementReason());
        return snapshot;
    }

    private Map<String, Object> decisionSnapshot(
            StudentDismissalAuthorization authorization, Evaluation decision, Instant at, Branch branch) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("decisionCode", decision.code().name());
        snapshot.put("evaluatedAt", at.toString());
        snapshot.put("branchTimeZone", branch.getTimezone());
        snapshot.put("authorizationUpdatedAt",
                authorization == null || authorization.getUpdatedAt() == null
                        ? null : authorization.getUpdatedAt().toString());
        snapshot.put("parentDecision", decisionSnapshot(authorization, StudentDismissalDecisionSource.PARENT));
        snapshot.put("schoolDecision", decisionSnapshot(authorization, StudentDismissalDecisionSource.SCHOOL));
        snapshot.put("explanation", decision.explanation());
        return snapshot;
    }

    private Map<String, Object> decisionSnapshot(
            StudentDismissalAuthorization authorization, StudentDismissalDecisionSource source) {
        if (authorization == null) {
            return Map.of();
        }
        return decisionRepository.findByAuthorizationIdAndDecisionSource(authorization.getId(), source)
                .map(this::decisionSnapshot)
                .orElseGet(Map::of);
    }

    private List<TimeWindow> requestWindows(List<DismissalTimeWindowRequest> requests, boolean required) {
        List<DismissalTimeWindowRequest> source = requests == null ? List.of() : requests;
        if (source.size() > MAX_WINDOWS) {
            throw badRequest("No more than " + MAX_WINDOWS + " dismissal time windows may be configured.");
        }
        if (required && source.isEmpty()) {
            throw badRequest("At least one permitted dismissal time window is required.");
        }
        List<TimeWindow> windows = source.stream().map(request -> {
            if (request == null || !request.isValidWindow()) {
                throw badRequest("Dismissal windows must be same-day and start before end.");
            }
            return new TimeWindow(
                    DayOfWeek.of(request.dayOfWeek()), request.startTime(), request.endTime());
        }).sorted(Comparator.comparing(TimeWindow::dayOfWeek)
                .thenComparing(TimeWindow::startInclusive))
                .toList();
        TimeWindow previous = null;
        for (TimeWindow window : windows) {
            if (previous != null && previous.dayOfWeek() == window.dayOfWeek()
                    && window.startInclusive().isBefore(previous.endExclusive())) {
                throw badRequest("Dismissal time windows for the same day must not overlap.");
            }
            previous = window;
        }
        return windows;
    }

    private StudentProfile requireLinkedStudent(UUID studentId, UUID parentUserId, boolean lock) {
        UUID organizationId = organizationId();
        if (!parentPortalAccessService.isParentPortalUser(parentUserId, organizationId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Parent portal access is required.");
        }
        if (!parentPortalAccessService.isLinkedChild(parentUserId, studentId, organizationId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not linked to this student.");
        }
        StudentProfile student = studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found."));
        if (lock) {
            student = studentProfileRepository.findForGateMovement(
                            student.getId(), student.getBranch().getId(), organizationId)
                    .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found."));
        }
        return student;
    }

    private StudentProfile requireActiveBranchStudent(UUID studentId, boolean lock) {
        UUID organizationId = organizationId();
        UUID branchId = branchId();
        StudentProfile student = (lock
                ? studentProfileRepository.findForGateMovement(studentId, branchId, organizationId)
                : studentProfileRepository.findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId))
                .filter(this::isActiveStudent)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found."));
        return student;
    }

    private boolean isActiveStudent(StudentProfile student) {
        return !Boolean.TRUE.equals(student.getIsArchived())
                && student.getEnrollmentStatus() == EnrollmentStatus.ACTIVE;
    }

    private boolean isOnCampus(StudentProfile student, Instant at) {
        GateEvent latest = gateEventRepository
                .findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                        organizationId(), student.getBranch().getId(), student.getId())
                .orElse(null);
        return latest != null && latest.getEventType() == GateEventType.ARRIVAL
                && latest.getEventTime() != null && !latest.getEventTime().isAfter(at);
    }

    private GateConfiguration lockOrCreateConfiguration(Branch branch) {
        UUID organizationId = organizationId();
        gateConfigurationRepository.insertDefaultIfMissing(organizationId, branch.getId());
        return gateConfigurationRepository.findForUpdateByBranchIdAndOrganizationId(
                        branch.getId(), organizationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Gate configuration could not be created."));
    }

    private Branch requireBranch(UUID branchId) {
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Branch is required.");
        }
        return branchRepository.findByIdAndOrganizationId(branchId, organizationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found."));
    }

    private void validateBranchContext(UUID branchId) {
        UUID activeBranchId = BranchContext.getBranchId();
        if (activeBranchId != null && !activeBranchId.equals(branchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The requested branch is not active.");
        }
    }

    private User requireActor(UUID actorId) {
        if (actorId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user is required.");
        }
        return userRepository.findById(actorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user is required."));
    }

    private UUID organizationId() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required.");
        }
        return organizationId;
    }

    private UUID branchId() {
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Branch context is required.");
        }
        return branchId;
    }

    private String studentName(StudentProfile student) {
        return (student.getFirstName() + " " + student.getLastName()).trim();
    }

    private String className(StudentProfile student) {
        return student.getCurrentClassSection() == null || student.getCurrentClassSection().getClasses() == null
                ? null
                : student.getCurrentClassSection().getClasses().getName();
    }

    private String classSectionName(StudentProfile student) {
        return student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName();
    }

    private String photoUrl(StudentProfile student) {
        return student.getProfilePhotoAssetId() == null
                ? null
                : "/gate/dismissals/students/" + student.getId() + "/photo";
    }

    private ZoneId zoneFor(Branch branch) {
        try {
            return branch.getTimezone() == null || branch.getTimezone().isBlank()
                    ? ZoneId.of("UTC")
                    : ZoneId.of(branch.getTimezone());
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The branch timezone is not configured correctly.");
        }
    }

    private void validateSuspendedThrough(LocalDate through, Branch branch) {
        if (through != null && through.isBefore(LocalDate.now(zoneFor(branch)))) {
            throw badRequest("Suspension end date must be today or later.");
        }
    }

    private com.empuci.school_mgt_system.modules.gate.enums.GateClassification classifyDeparture(
            GateConfiguration configuration, LocalTime eventTime) {
        if (configuration == null || configuration.getDismissalTime() == null) {
            return null;
        }
        int earlyDepartureMinutes = configuration.getEarlyDepartureMinutes() == null
                ? 0
                : configuration.getEarlyDepartureMinutes();
        LocalTime earlyCutoff = configuration.getDismissalTime().minusMinutes(earlyDepartureMinutes);
        return eventTime.isBefore(earlyCutoff)
                ? com.empuci.school_mgt_system.modules.gate.enums.GateClassification.EARLY_DEPARTURE
                : null;
    }

    private String sanitizeNotes(String notes) {
        if (notes == null) {
            return null;
        }
        String cleaned = notes.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").trim();
        return cleaned.length() > 2000 ? cleaned.substring(0, 2000) : cleaned;
    }

    private String dateString(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
