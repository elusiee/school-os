package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.dto.request.GateDismissalRestrictionRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateDismissalRestrictionPreviewRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GatePolicyTargetRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ParentPickupPreferenceRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ParentRelationshipReconciliationRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentPickupRequirementRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDismissalRestrictionResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDismissalRestrictionPreviewResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateParentRelationshipCandidateResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateParentRelationshipReconciliationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentPickupPreferencesResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentPickupRequirementResponse;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyBulkOperation;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRule;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleHistory;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleStudent;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleTarget;
import com.empuci.school_mgt_system.modules.gate.entity.GateParentRelationshipReconciliation;
import com.empuci.school_mgt_system.modules.gate.entity.GateParentRelationshipHistory;
import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyBulkOperationStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleAuthority;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleCategory;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleScope;
import com.empuci.school_mgt_system.modules.gate.repository.GateParentRelationshipReconciliationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateParentRelationshipHistoryRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyBulkOperationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleHistoryRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleStudentRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleTargetRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentRelationship;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GatePolicyManagementService {
    private static final String PREFERENCE_CONFLICT_PREFIX = "PICKUP_PREFERENCE_RESTRICTION_CONFLICT:";
    private static final String PREFERENCE_POLICY_UNAVAILABLE_PREFIX = "PICKUP_POLICY_UNAVAILABLE:";

    private final GatePolicyRuleRepository ruleRepository;
    private final GatePolicyRuleTargetRepository targetRepository;
    private final GatePolicyRuleStudentRepository ruleStudentRepository;
    private final GatePolicyRuleHistoryRepository ruleHistoryRepository;
    private final GateParentRelationshipReconciliationRepository reconciliationRepository;
    private final GateParentRelationshipHistoryRepository reconciliationHistoryRepository;
    private final GatePolicyBulkOperationRepository bulkOperationRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final ClassesRepository classesRepository;
    private final ClassSectionRepository classSectionRepository;
    private final GatePolicyExpressionValidator expressionValidator;
    private final GatePolicyBulkOperationReceiptService bulkOperationReceiptService;
    private final GatePolicyEvaluator gatePolicyEvaluator;

    @Transactional(readOnly = true)
    public StudentPickupRequirementResponse getStudentPickupRequirement(UUID studentId) {
        if (studentId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student ID is required.");
        }
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        StudentProfile student = studentProfileRepository
                .findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found."));
        GatePolicyRule schoolRule = null;
        for (GatePolicyRule rule : ruleRepository.findActiveForScope(organizationId, branchId)) {
            if (rule.getAuthoritySource() != GatePolicyRuleAuthority.SCHOOL
                    || rule.getCategory() != GatePolicyRuleCategory.PICKUP_REQUIREMENT) {
                continue;
            }
            boolean targetsStudent = targetRepository
                    .findAllByOrganizationIdAndRule_Id(organizationId, rule.getId())
                    .stream()
                    .anyMatch(target -> target.getTargetType()
                                    == com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleTargetType.STUDENT
                            && student.getId().equals(target.getTargetId()));
            if (targetsStudent) {
                schoolRule = rule;
                break;
            }
        }
        GatePolicyEvaluator.Evaluation effective =
                gatePolicyEvaluator.evaluateForDisplay(student, Instant.now());
        return new StudentPickupRequirementResponse(
                schoolRule != null,
                schoolRule == null ? null : schoolRule.getId(),
                schoolRule == null ? null : schoolRule.getEffectiveStartDate(),
                schoolRule == null ? null : schoolRule.getEffectiveEndDate(),
                schoolRule == null ? null : schoolRule.getReason(),
                effective.pickupRequired(),
                !effective.failClosed(),
                effective.restrictionMatched() || effective.failClosed(),
                effective.explanation());
    }

    @Transactional(readOnly = true)
    public ParentPickupPreferencesResponse getParentPickupPreferences(UUID parentUserId) {
        UUID organizationId = organizationId();
        requireActor(parentUserId, organizationId);
        List<ParentStudentMapping> linkedChildren =
                parentMappingRepository.findByParentAndOrganization(parentUserId, organizationId);
        if (linkedChildren.isEmpty()) {
            return new ParentPickupPreferencesResponse(List.of());
        }

        List<UUID> linkedStudentIds = linkedChildren.stream()
                .map(mapping -> mapping.getStudentProfile().getId())
                .distinct()
                .toList();
        Map<UUID, List<ParentStudentMapping>> mappingsByStudent =
                parentMappingRepository.findByStudentIdsAndOrganization(linkedStudentIds, organizationId)
                        .stream()
                        .collect(java.util.stream.Collectors.groupingBy(
                                mapping -> mapping.getStudentProfile().getId()));
        List<GatePolicyRule> rules =
                ruleRepository.findActiveParentPickupPreferences(organizationId, parentUserId);
        Map<UUID, List<ParentPickupPreferencesResponse.PreferenceRule>> rulesByStudent =
                new LinkedHashMap<>();
        linkedStudentIds.forEach(studentId -> rulesByStudent.put(studentId, new ArrayList<>()));
        if (!rules.isEmpty()) {
            Map<UUID, GatePolicyRule> rulesById = rules.stream()
                    .collect(java.util.stream.Collectors.toMap(GatePolicyRule::getId, rule -> rule));
            for (GatePolicyRuleStudent snapshot : ruleStudentRepository
                    .findAllByOrganizationIdAndRule_IdIn(organizationId, List.copyOf(rulesById.keySet()))) {
                UUID studentId = snapshot.getStudentProfile().getId();
                GatePolicyRule rule = snapshot.getRule();
                if (!rulesByStudent.containsKey(studentId) || !rulesById.containsKey(rule.getId())) {
                    continue;
                }
                rulesByStudent.get(studentId).add(new ParentPickupPreferencesResponse.PreferenceRule(
                        rule.getId(),
                        rule.getReason(),
                        rule.getEffectiveStartDate(),
                        rule.getEffectiveEndDate(),
                        rule.getExpression()));
            }
        }

        List<ParentPickupPreferencesResponse.ChildPreference> preferences = new ArrayList<>();
        for (ParentStudentMapping linked : linkedChildren) {
            StudentProfile student = linked.getStudentProfile();
            UUID studentId = student.getId();
            List<ParentStudentMapping> studentMappings =
                    mappingsByStudent.getOrDefault(studentId, List.of());
            var reconciliation = reconciliationRepository
                    .findByOrganization_IdAndStudentProfile_Id(organizationId, studentId);
            boolean canManage = reconciliation
                    .filter(item -> item.getStatus() == GateParentRelationshipStatus.RESOLVED)
                    .map(item -> item.getResolvedParentUser() != null
                            && item.getResolvedParentUser().getId().equals(parentUserId)
                            && studentMappings.stream().anyMatch(mapping ->
                                    mapping.getParent().getId().equals(parentUserId)))
                    .orElseGet(() -> {
                        boolean reconciliationAllowsManagement = reconciliation.isEmpty()
                                || reconciliation.get().getStatus() == GateParentRelationshipStatus.NOT_REQUIRED;
                        return reconciliationAllowsManagement
                                && studentMappings.size() == 1
                                && studentMappings.getFirst().getParent().getId().equals(parentUserId);
                    });
            List<ParentPickupPreferencesResponse.PreferenceRule> studentRules =
                    rulesByStudent.getOrDefault(studentId, List.of());
            GatePolicyEvaluator.Evaluation effective =
                    gatePolicyEvaluator.evaluateForDisplay(student, Instant.now());
            String schoolRestrictionReason = effective.restrictionMatched()
                    ? Objects.requireNonNullElse(
                            schoolRestrictionReason(organizationId, student, effective),
                            "A school dismissal restriction is active.")
                    : effective.failClosed()
                            ? "The school could not confirm whether your child may leave."
                            : null;
            preferences.add(new ParentPickupPreferencesResponse.ChildPreference(
                    studentId,
                    !studentRules.isEmpty(),
                    canManage,
                    List.copyOf(studentRules),
                    effective.pickupRequired(),
                    !effective.failClosed(),
                    effective.restrictionMatched() || effective.failClosed(),
                    effective.explanation(),
                    schoolRestrictionReason));
        }
        return new ParentPickupPreferencesResponse(List.copyOf(preferences));
    }

    @Transactional
    public GatePolicyRule updateStudentPickupRequirement(
            UUID studentId,
            StudentPickupRequirementRequest request,
            UUID actorUserId) {
        if (request == null || studentId == null || request.required() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup requirement payload is required.");
        }
        if (request.reason() == null || request.reason().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required.");
        }
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        StudentProfile student = studentProfileRepository
                .findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found."));

        disableExistingStudentSchoolRules(
                organizationId, student, GatePolicyRuleCategory.PICKUP_REQUIREMENT);
        if (!request.required()) {
            return null;
        }
        User actor = requireActor(actorUserId, organizationId);
        Map<String, Object> expression = Map.of(
                "schemaVersion", 1,
                "root", Map.of(
                        "type", "WEEKDAY",
                        "values", List.of(1, 2, 3, 4, 5, 6, 7)));
        GatePolicyRule rule = GatePolicyRule.builder()
                .organization(student.getOrganization())
                .branch(student.getBranch())
                .scope(GatePolicyRuleScope.BRANCH)
                .category(GatePolicyRuleCategory.PICKUP_REQUIREMENT)
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .status(GatePolicyRuleStatus.ACTIVE)
                .effectiveStartDate(request.effectiveStartDate())
                .effectiveEndDate(request.effectiveEndDate())
                .expressionSchemaVersion(expressionSchemaVersion(expression))
                .expression(expression)
                .reason(request.reason().trim())
                .createdBy(actor)
                .updatedBy(actor)
                .build();
        validateDates(rule);
        rule = ruleRepository.saveAndFlush(rule);
        GatePolicyRuleTarget target = GatePolicyRuleTarget.builder()
                .organizationId(organizationId)
                .rule(rule)
                .targetType(com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleTargetType.STUDENT)
                .targetId(student.getId())
                .build();
        targetRepository.saveAndFlush(target);
        ruleHistoryRepository.save(GatePolicyRuleHistory.builder()
                .organizationId(organizationId)
                .rule(rule)
                .action(com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.ACTIVATED)
                .actor(actor)
                .reason(request.reason().trim())
                .afterState(Map.of(
                        "required", true,
                        "studentId", student.getId().toString()))
                .build());
        return rule;
    }

    @Transactional
    public GatePolicyRule updateDismissalRestriction(
            UUID ruleId,
            GateDismissalRestrictionRequest request,
            UUID actorUserId) {
        if (ruleId == null || request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Rule ID and restriction payload are required.");
        }
        UUID organizationId = organizationId();
        GatePolicyRule rule = ruleRepository.findById(ruleId)
                .filter(candidate -> candidate.getOrganization() != null
                        && organizationId.equals(candidate.getOrganization().getId()))
                .filter(candidate -> candidate.getCategory() == GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Dismissal restriction not found."));
        if (!expressionValidator.isValid(request.expression())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The dismissal restriction expression is invalid.");
        }
        User actor = requireActor(actorUserId, organizationId);
        rule.setExpression(request.expression());
        rule.setExpressionSchemaVersion(expressionSchemaVersion(request.expression()));
        rule.setEffectiveStartDate(request.effectiveStartDate());
        rule.setEffectiveEndDate(request.effectiveEndDate());
        rule.setStatus(Boolean.TRUE.equals(request.active())
                ? GatePolicyRuleStatus.ACTIVE
                : GatePolicyRuleStatus.DISABLED);
        boolean wholeSchool = request.targets().stream()
                .anyMatch(target -> target.targetType()
                        == com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleTargetType.WHOLE_SCHOOL);
        rule.setScope(wholeSchool
                ? GatePolicyRuleScope.WHOLE_SCHOOL
                : GatePolicyRuleScope.BRANCH);
        if (wholeSchool) {
            rule.setBranch(null);
        } else if (rule.getBranch() == null) {
            UUID branchId = BranchContext.getBranchId();
            if (branchId != null) {
                rule.setBranch(branchRepository.findByIdAndOrganizationId(
                        branchId, organizationId).orElse(null));
            }
        }
        rule.setReason(request.reason().trim());
        rule.setUpdatedBy(actor);
        validateDates(rule);
        rule = ruleRepository.saveAndFlush(rule);
        targetRepository.deleteAll(
                targetRepository.findAllByOrganizationIdAndRule_Id(
                        organizationId, rule.getId()));
        for (GatePolicyTargetRequest targetRequest : request.targets()) {
            validateTarget(organizationId,
                    rule.getBranch() == null ? BranchContext.getBranchId() : rule.getBranch().getId(),
                    targetRequest);
            targetRepository.save(GatePolicyRuleTarget.builder()
                    .organizationId(organizationId)
                    .rule(rule)
                    .targetType(targetRequest.targetType())
                    .targetId(targetRequest.targetId())
                    .minimumAge(targetRequest.minimumAge())
                    .maximumAge(targetRequest.maximumAge())
                    .build());
        }
        ruleHistoryRepository.save(GatePolicyRuleHistory.builder()
                .organizationId(organizationId)
                .rule(rule)
                .action(Boolean.TRUE.equals(request.active())
                        ? com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.ACTIVATED
                        : com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.UPDATED)
                .actor(actor)
                .reason(request.reason().trim())
                .afterState(Map.of(
                        "active", Boolean.TRUE.equals(request.active()),
                        "ruleId", rule.getId().toString()))
                .build());
        return rule;
    }

    @Transactional(readOnly = true)
    public List<GateDismissalRestrictionResponse> listDismissalRestrictions() {
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        return ruleRepository.findActiveForScope(organizationId, branchId).stream()
                .filter(rule -> rule.getCategory() == GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .map(rule -> new GateDismissalRestrictionResponse(
                        rule.getId(),
                        rule.getScope().name(),
                        rule.getStatus().name(),
                        rule.getEffectiveStartDate(),
                        rule.getEffectiveEndDate(),
                        rule.getExpression(),
                        targetRepository.findAllByOrganizationIdAndRule_Id(
                                organizationId, rule.getId()).stream()
                                .map(target -> new GatePolicyTargetRequest(
                                        target.getTargetType(),
                                        target.getTargetId(),
                                        target.getMinimumAge(),
                                        target.getMaximumAge()))
                                .toList(),
                        rule.getReason()))
                .toList();
    }

    @Transactional(readOnly = true)
    public GateDismissalRestrictionPreviewResponse previewDismissalRestriction(
            GateDismissalRestrictionPreviewRequest request) {
        if (request == null || request.studentProfileId() == null
                || request.expression() == null
                || !expressionValidator.isValid(request.expression())
                || !Integer.valueOf(2).equals(request.expression().get("schemaVersion"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A valid current-format rule expression and student are required.");
        }
        if (request.effectiveStartDate() != null && request.effectiveEndDate() != null
                && request.effectiveStartDate().isAfter(request.effectiveEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Effective start date must not be after the end date.");
        }
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        StudentProfile student = studentProfileRepository
                .findByIdAndBranchIdAndOrganizationId(
                        request.studentProfileId(), branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Student not found in the active branch."));
        Instant evaluatedAt = Instant.now();
        ZoneId branchZone;
        try {
            branchZone = ZoneId.of(student.getBranch().getTimezone());
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "The active branch timezone cannot be evaluated.");
        }
        var localDate = evaluatedAt.atZone(branchZone).toLocalDate();
        boolean effective = (request.effectiveStartDate() == null
                || !localDate.isBefore(request.effectiveStartDate()))
                && (request.effectiveEndDate() == null
                || !localDate.isAfter(request.effectiveEndDate()));
        boolean matches = effective
                && gatePolicyEvaluator.previewExpressionForStudent(
                        student, request.expression(), evaluatedAt);
        String explanation = !effective
                ? "This rule is not effective for the current date."
                : matches
                ? "This rule matches the student at the current branch time and would block ordinary release."
                : "This rule does not match the student at the current branch time.";
        String studentName = java.util.stream.Stream.of(student.getFirstName(), student.getLastName())
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(name -> !name.isBlank())
                .collect(java.util.stream.Collectors.joining(" "));
        return new GateDismissalRestrictionPreviewResponse(
                student.getId(),
                studentName.isBlank() ? student.getAdmissionNumber() : studentName,
                matches,
                evaluatedAt,
                explanation);
    }

    @Transactional
    public void disableDismissalRestriction(
            UUID ruleId,
            String reason,
            UUID actorUserId) {
        UUID organizationId = organizationId();
        GatePolicyRule rule = ruleRepository.findById(ruleId)
                .filter(candidate -> candidate.getOrganization() != null
                        && organizationId.equals(candidate.getOrganization().getId()))
                .filter(candidate -> candidate.getCategory() == GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Dismissal restriction not found."));
        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required.");
        }
        User actor = requireActor(actorUserId, organizationId);
        rule.setStatus(GatePolicyRuleStatus.DISABLED);
        rule.setUpdatedBy(actor);
        ruleRepository.save(rule);
        ruleHistoryRepository.save(GatePolicyRuleHistory.builder()
                .organizationId(organizationId)
                .rule(rule)
                .action(com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.DISABLED)
                .actor(actor)
                .reason(reason.trim())
                .afterState(Map.of("active", false, "ruleId", rule.getId().toString()))
                .build());
    }

    @Transactional
    public GateParentRelationshipReconciliation flagParentRelationship(
            UUID studentId,
            GateParentRelationshipStatus status,
            String reason,
            UUID actorUserId) {
        if (studentId == null
                || status == GateParentRelationshipStatus.RESOLVED
                || (status != GateParentRelationshipStatus.ZERO_PARENT_LINK
                && status != GateParentRelationshipStatus.MULTIPLE_PARENT_LINKS)
                || reason == null
                || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Student, unresolved status and reason are required.");
        }
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        StudentProfile student = studentProfileRepository
                .findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Student not found."));
        User actor = requireActor(actorUserId, organizationId);
        var reconciliation = reconciliationRepository
                .findByOrganization_IdAndStudentProfile_Id(organizationId, studentId)
                .orElseGet(() -> GateParentRelationshipReconciliation.builder()
                        .organization(student.getOrganization())
                        .studentProfile(student)
                        .status(status)
                        .build());
        GateParentRelationshipStatus beforeStatus = reconciliation.getStatus();
        reconciliation.setStatus(status);
        reconciliation.setResolvedParentUser(null);
        reconciliation.setResolvedBy(null);
        reconciliation.setResolvedAt(null);
        reconciliation.setResolutionReason(null);
        reconciliation = reconciliationRepository.saveAndFlush(reconciliation);
        reconciliationHistoryRepositorySave(
                reconciliation,
                organizationId,
                com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipHistoryAction.FLAGGED,
                actor,
                reason.trim(),
                beforeStatus);
        return reconciliation;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<GateParentRelationshipReconciliationResponse> listParentRelationshipReconciliations(
            Pageable pageable) {
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        List<GateParentRelationshipStatus> unresolvedStatuses = List.of(
                GateParentRelationshipStatus.ZERO_PARENT_LINK,
                GateParentRelationshipStatus.MULTIPLE_PARENT_LINKS);
        Page<StudentProfile> unresolved =
                studentProfileRepository.findParentRelationshipIssues(
                        organizationId, branchId, unresolvedStatuses, pageable);
        List<UUID> studentIds = unresolved.getContent().stream().map(StudentProfile::getId).toList();
        Map<UUID, List<GateParentRelationshipCandidateResponse>> candidatesByStudent = new LinkedHashMap<>();
        Map<UUID, List<User>> linkedParentsByStudent = new LinkedHashMap<>();
        Map<UUID, GateParentRelationshipStatus> persistedStatuses = new LinkedHashMap<>();
        if (!studentIds.isEmpty()) {
            for (ParentStudentMapping mapping : parentMappingRepository
                    .findByStudentIdsAndOrganization(studentIds, organizationId)) {
                User parent = mapping.getParent();
                if (Boolean.TRUE.equals(parent.getIsActive())
                        && !Boolean.TRUE.equals(parent.getIsArchived())) {
                    linkedParentsByStudent.computeIfAbsent(
                            mapping.getStudentProfile().getId(), ignored -> new ArrayList<>()).add(parent);
                }
            }
            reconciliationRepository.findAllByOrganization_IdAndStudentProfile_IdInAndStatusIn(
                            organizationId, studentIds, unresolvedStatuses)
                    .forEach(item -> persistedStatuses.put(
                            item.getStudentProfile().getId(), item.getStatus()));
            List<User> activeBranchParents =
                    userRepository.findActiveParentCandidatesByOrganizationAndBranch(
                            organizationId, branchId);
            for (StudentProfile student : unresolved.getContent()) {
                List<User> linkedParents =
                        linkedParentsByStudent.getOrDefault(student.getId(), List.of());
                GateParentRelationshipStatus status = linkedParents.isEmpty()
                        ? GateParentRelationshipStatus.ZERO_PARENT_LINK
                        : linkedParents.size() > 1
                                ? GateParentRelationshipStatus.MULTIPLE_PARENT_LINKS
                                : persistedStatuses.getOrDefault(
                                        student.getId(), GateParentRelationshipStatus.RESOLVED);
                List<User> candidates = status == GateParentRelationshipStatus.ZERO_PARENT_LINK
                        ? activeBranchParents
                        : linkedParents;
                candidatesByStudent.put(
                        student.getId(),
                        candidates.stream()
                                .distinct()
                                .map(parent -> new GateParentRelationshipCandidateResponse(
                                        parent.getId(), parent.getFirstName(), parent.getLastName()))
                                .toList());
            }
        }
        return unresolved.map(student -> {
            List<User> linkedParents = linkedParentsByStudent.getOrDefault(student.getId(), List.of());
            GateParentRelationshipStatus status = linkedParents.isEmpty()
                    ? GateParentRelationshipStatus.ZERO_PARENT_LINK
                    : linkedParents.size() > 1
                            ? GateParentRelationshipStatus.MULTIPLE_PARENT_LINKS
                            : persistedStatuses.getOrDefault(
                                    student.getId(), GateParentRelationshipStatus.RESOLVED);
            return new GateParentRelationshipReconciliationResponse(
                    student.getId(),
                    student.getFirstName(),
                    student.getLastName(),
                    student.getAdmissionNumber(),
                    status,
                    candidatesByStudent.getOrDefault(student.getId(), List.of()));
        });
    }

    @Transactional
    public GateParentRelationshipReconciliation resolveParentRelationship(
            UUID studentId,
            ParentRelationshipReconciliationRequest request,
            UUID actorUserId) {
        if (studentId == null || request == null
                || request.resolvedParentUserId() == null
                || request.reason() == null
                || request.reason().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Student, resolved parent account and reason are required.");
        }
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        StudentProfile student = studentProfileRepository
                .findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Student not found."));
        List<ParentStudentMapping> mappings =
                parentMappingRepository.findByStudentIdsAndOrganization(
                        List.of(studentId), organizationId);
        User parent = userRepository.findByOrganizationIdAndId(
                        organizationId, request.resolvedParentUserId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Resolved parent account is outside the tenant."));
        if (!Boolean.TRUE.equals(parent.getIsActive())
                || Boolean.TRUE.equals(parent.getIsArchived())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The resolved parent account is not active.");
        }
        boolean alreadyLinked = mappings.stream().anyMatch(mapping ->
                mapping.getParent().getId().equals(request.resolvedParentUserId())
                        && organizationId.equals(mapping.getOrganizationId()));
        boolean hasActiveLinkedParent = mappings.stream().anyMatch(mapping ->
                Boolean.TRUE.equals(mapping.getParent().getIsActive())
                        && !Boolean.TRUE.equals(mapping.getParent().getIsArchived()));
        if (!alreadyLinked) {
            if (!hasActiveLinkedParent) {
                if (!userRoleAssignmentRepository.hasActiveParentRoleInBranch(
                        parent.getId(), organizationId, branchId)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Choose an active parent account for this branch.");
                }
                parentMappingRepository.save(ParentStudentMapping.builder()
                        .organizationId(organizationId)
                        .parent(parent)
                        .studentProfile(student)
                        .relationship(ParentStudentRelationship.GUARDIAN)
                        .isPrimaryContact(true)
                        .build());
            } else {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Multiple existing mappings require explicit selection of an already-linked parent.");
            }
        }
        User actor = requireActor(actorUserId, organizationId);
        var reconciliation = reconciliationRepository
                .findByOrganization_IdAndStudentProfile_Id(organizationId, studentId)
                .orElseGet(() -> GateParentRelationshipReconciliation.builder()
                        .organization(student.getOrganization())
                        .studentProfile(student)
                        .status(GateParentRelationshipStatus.ZERO_PARENT_LINK)
                        .build());
        GateParentRelationshipStatus beforeStatus = reconciliation.getStatus();
        reconciliation.setStatus(GateParentRelationshipStatus.RESOLVED);
        reconciliation.setResolvedParentUser(parent);
        reconciliation.setResolvedBy(actor);
        reconciliation.setResolvedAt(Instant.now());
        reconciliation.setResolutionReason(request.reason().trim());
        reconciliation = reconciliationRepository.saveAndFlush(reconciliation);
        reconciliationHistoryRepositorySave(
                reconciliation,
                organizationId,
                com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipHistoryAction.RESOLVED,
                actor,
                request.reason().trim(),
                beforeStatus);
        return reconciliation;
    }

    @Transactional
    public GatePolicyRule createDismissalRestriction(
            GateDismissalRestrictionRequest request,
            UUID actorUserId) {
        if (request == null
                || request.expression() == null
                || request.targets() == null
                || request.targets().isEmpty()
                || request.reason() == null
                || request.reason().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Dismissal restriction target, expression and reason are required.");
        }
        UUID organizationId = organizationId();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An active branch is required.");
        }
        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found."));
        if (!expressionValidator.isValid(request.expression())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The dismissal restriction expression is invalid.");
        }
        User actor = requireActor(actorUserId, organizationId);
        boolean wholeSchool = request.targets().stream()
                .anyMatch(target -> target.targetType()
                        == com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleTargetType.WHOLE_SCHOOL);
        GatePolicyRule rule = GatePolicyRule.builder()
                .organization(branch.getOrganization())
                .branch(Boolean.TRUE.equals(request.active()) && !wholeSchool ? branch : null)
                .scope(wholeSchool
                        ? GatePolicyRuleScope.WHOLE_SCHOOL
                        : GatePolicyRuleScope.BRANCH)
                .category(GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .authoritySource(GatePolicyRuleAuthority.SCHOOL)
                .status(Boolean.TRUE.equals(request.active())
                        ? GatePolicyRuleStatus.ACTIVE
                        : GatePolicyRuleStatus.DISABLED)
                .effectiveStartDate(request.effectiveStartDate())
                .effectiveEndDate(request.effectiveEndDate())
                .expressionSchemaVersion(expressionSchemaVersion(request.expression()))
                .expression(request.expression())
                .reason(request.reason().trim())
                .createdBy(actor)
                .updatedBy(actor)
                .build();
        validateDates(rule);
        rule = ruleRepository.saveAndFlush(rule);
        for (GatePolicyTargetRequest targetRequest : request.targets()) {
            if (targetRequest == null || targetRequest.targetType() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every target is required.");
            }
            validateTarget(organizationId, branchId, targetRequest);
            GatePolicyRuleTarget target = GatePolicyRuleTarget.builder()
                    .organizationId(organizationId)
                    .rule(rule)
                    .targetType(targetRequest.targetType())
                    .targetId(targetRequest.targetId())
                    .minimumAge(targetRequest.minimumAge())
                    .maximumAge(targetRequest.maximumAge())
                    .build();
            targetRepository.saveAndFlush(target);
        }
        ruleHistoryRepository.save(GatePolicyRuleHistory.builder()
                .organizationId(organizationId)
                .rule(rule)
                .action(Boolean.TRUE.equals(request.active())
                        ? com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.ACTIVATED
                        : com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.DISABLED)
                .actor(actor)
                .reason(request.reason().trim())
                .afterState(Map.of("active", Boolean.TRUE.equals(request.active())))
                .build());
        return rule;
    }

    @Transactional
    public GatePolicyBulkOperation updateParentPreferences(
            UUID parentUserId,
            ParentPickupPreferenceRequest request) {
        if (request == null
                || request.studentIds() == null
                || request.studentIds().isEmpty()
                || request.expression() == null
                || request.reason() == null
                || request.reason().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Parent preference student list, expression and reason are required.");
        }
        if (!expressionValidator.isValidParentExpression(request.expression())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The parent pickup expression is invalid.");
        }
        UUID organizationId = organizationId();
        UUID operationId = request.operationId() == null
                ? UUID.randomUUID()
                : request.operationId();
        var existing = bulkOperationRepository
                .findForUpdateByOrganization_IdAndOperationId(organizationId, operationId);
        if (existing.isPresent()) {
            if (!existing.get().getParentUser().getId().equals(parentUserId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Operation ID belongs to a different parent account.");
            }
            String fingerprint = fingerprint(parentUserId, request);
            if (!existing.get().getPayloadFingerprint().equals(fingerprint)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Operation ID belongs to a different parent preference request.");
            }
            if (existing.get().getStatus() == GatePolicyBulkOperationStatus.COMPLETED) {
                return existing.get();
            }
            if (existing.get().getStatus() == GatePolicyBulkOperationStatus.PROCESSING) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Operation is already processing; retry after it completes.");
            }
            if (existing.get().getStatus() == GatePolicyBulkOperationStatus.FAILED) {
                existing.get().setStatus(GatePolicyBulkOperationStatus.PROCESSING);
                existing.get().setFailedStudentId(null);
                existing.get().setFailureValidation(null);
                existing.get().setCompletedAt(null);
            }
        }

        User parent = requireActor(parentUserId, organizationId);
        List<UUID> studentIds = new ArrayList<>(request.studentIds().stream().distinct().toList());
        String fingerprint = fingerprint(parentUserId, request);
        GatePolicyBulkOperation operation = existing.orElseGet(() ->
                GatePolicyBulkOperation.builder()
                        .organization(parent.getOrganization())
                        .operationId(operationId)
                        .parentUser(parent)
                        .status(GatePolicyBulkOperationStatus.PROCESSING)
                        .payloadFingerprint(fingerprint)
                        .build());
        if (!operation.getPayloadFingerprint().equals(fingerprint)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Operation ID belongs to a different parent preference request.");
        }
        operation.setStudentIds(studentIds);
        operation.setOutcomeDetails(Map.of(
                "outcome", "PROCESSING",
                "studentCount", studentIds.size()));
        bulkOperationRepository.saveAndFlush(operation);

        for (UUID studentId : studentIds) {
            try {
                StudentProfile student = studentProfileRepository
                        .findByIdAndOrganizationId(studentId, organizationId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Invalid selected child: " + studentId));
                List<ParentStudentMapping> mappings =
                        parentMappingRepository.findAllByStudentProfileIdIn(List.of(student.getId()));
                var reconciliation = reconciliationRepository
                        .findByOrganization_IdAndStudentProfile_Id(
                                organizationId, student.getId());
                if (reconciliation.isPresent()
                        && reconciliation.get().getStatus() == GateParentRelationshipStatus.RESOLVED
                        && reconciliation.get().getResolvedParentUser() != null) {
                    if (!reconciliation.get().getResolvedParentUser().getId().equals(parentUserId)
                            || !mappings.stream().anyMatch(mapping ->
                                    mapping.getParent().getId().equals(parentUserId))) {
                        throw new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Selected child is not linked to the reconciled parent account: " + studentId);
                    }
                } else if (reconciliation.isPresent()
                        && reconciliation.get().getStatus() != GateParentRelationshipStatus.RESOLVED
                        && reconciliation.get().getStatus() != GateParentRelationshipStatus.NOT_REQUIRED) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Parent-student relationship requires reconciliation: " + studentId);
                } else if (mappings.size() != 1
                        || !mappings.getFirst().getParent().getId().equals(parentUserId)
                        || !organizationId.equals(mappings.getFirst().getOrganizationId())) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Selected child is not linked uniquely to this parent account: " + studentId);
                }
                String preferenceConflict = parentPreferenceConflict(
                        organizationId, student, request, Instant.now());
                if (preferenceConflict != null) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, preferenceConflict);
                }
            } catch (ResponseStatusException exception) {
                operation.setStatus(GatePolicyBulkOperationStatus.FAILED);
                operation.setCompletedAt(Instant.now());
                operation.setFailedStudentId(studentId);
                operation.setFailureValidation(exception.getReason());
                operation.setOutcomeDetails(Map.of(
                        "outcome", "FAILED",
                        "studentId", studentId.toString(),
                        "reason", exception.getReason()));
                bulkOperationRepository.saveAndFlush(operation);
                bulkOperationReceiptService.markFailed(operation);
                throw exception;
            }
        }

        GatePolicyRule rule = null;
        if (Boolean.TRUE.equals(request.enabled())) {
            removeParentPreferenceSnapshots(
                    organizationId, parentUserId, parent, studentIds, request.reason().trim());
            rule = GatePolicyRule.builder()
                    .organization(parent.getOrganization())
                    .scope(GatePolicyRuleScope.WHOLE_SCHOOL)
                    .category(GatePolicyRuleCategory.PICKUP_REQUIREMENT)
                    .authoritySource(GatePolicyRuleAuthority.PARENT)
                    .parentUser(parent)
                    .status(GatePolicyRuleStatus.ACTIVE)
                    .effectiveStartDate(request.effectiveStartDate())
                    .effectiveEndDate(request.effectiveEndDate())
                    .expressionSchemaVersion(expressionSchemaVersion(request.expression()))
                    .expression(request.expression())
                    .reason(request.reason().trim())
                    .createdBy(parent)
                    .updatedBy(parent)
                    .build();
            validateDates(rule);
            rule = ruleRepository.saveAndFlush(rule);
            for (UUID studentId : studentIds) {
                StudentProfile student = studentProfileRepository
                        .findByIdAndOrganizationId(studentId, organizationId)
                        .orElseThrow();
                ruleStudentRepository.saveAndFlush(GatePolicyRuleStudent.builder()
                        .organizationId(organizationId)
                        .rule(rule)
                        .studentProfile(student)
                        .snapshotAt(Instant.now())
                        .build());
            }
            ruleHistoryRepository.save(GatePolicyRuleHistory.builder()
                    .organizationId(organizationId)
                    .rule(rule)
                    .action(com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.ACTIVATED)
                    .actor(parent)
                    .reason(request.reason().trim())
                    .afterState(Map.of(
                            "enabled", true,
                            "studentIds", studentIds.stream().map(UUID::toString).toList()))
                    .build());
        } else {
            removeParentPreferenceSnapshots(
                    organizationId, parentUserId, parent, studentIds, request.reason().trim());
        }

        operation.setStatus(GatePolicyBulkOperationStatus.COMPLETED);
        operation.setCompletedAt(Instant.now());
        operation.setFailedStudentId(null);
        operation.setFailureValidation(null);
        operation.setResultRuleIds(rule == null
                ? List.of()
                : List.of(rule.getId()));
        operation.setOutcomeDetails(Map.of(
                "outcome", "COMPLETED",
                "studentCount", studentIds.size()));
        return bulkOperationRepository.save(operation);
    }

    private String parentPreferenceConflict(
            UUID organizationId,
            StudentProfile student,
            ParentPickupPreferenceRequest request,
            Instant now) {
        if (Boolean.TRUE.equals(request.enabled())) {
            if (student.getBranch() == null || student.getBranch().getTimezone() == null) {
                return PREFERENCE_POLICY_UNAVAILABLE_PREFIX
                        + "School pickup rules could not be checked. Try again later.";
            }
            LocalDate localDate;
            try {
                localDate = now.atZone(ZoneId.of(student.getBranch().getTimezone())).toLocalDate();
            } catch (DateTimeException exception) {
                return PREFERENCE_POLICY_UNAVAILABLE_PREFIX
                        + "School pickup rules could not be checked. Try again later.";
            }
            if ((request.effectiveStartDate() != null
                    && localDate.isBefore(request.effectiveStartDate()))
                    || (request.effectiveEndDate() != null
                    && localDate.isAfter(request.effectiveEndDate()))) {
                return null;
            }
            try {
                if (!gatePolicyEvaluator.previewExpressionForStudent(
                        student, request.expression(), now)) {
                    return null;
                }
            } catch (IllegalArgumentException exception) {
                return PREFERENCE_POLICY_UNAVAILABLE_PREFIX
                        + "School pickup rules could not be checked. Try again later.";
            }
        }

        GatePolicyEvaluator.Evaluation evaluation =
                gatePolicyEvaluator.evaluateForDisplay(student, now);
        if (evaluation.failClosed()) {
            return PREFERENCE_POLICY_UNAVAILABLE_PREFIX
                    + "School pickup rules could not be checked. Try again later.";
        }
        if (!evaluation.restrictionMatched()) {
            return null;
        }

        String reason = schoolRestrictionReason(organizationId, student, evaluation);
        String studentName = java.util.stream.Stream.of(student.getFirstName(), student.getLastName())
                .filter(Objects::nonNull)
                .filter(name -> !name.isBlank())
                .collect(java.util.stream.Collectors.joining(" "));
        String childLabel = studentName.isBlank() ? "this child" : studentName;
        return PREFERENCE_CONFLICT_PREFIX + childLabel + ": "
                + (reason == null ? "A school dismissal restriction is active." : reason);
    }

    private String schoolRestrictionReason(
            UUID organizationId,
            StudentProfile student,
            GatePolicyEvaluator.Evaluation evaluation) {
        if (student.getBranch() == null) {
            return null;
        }
        Set<UUID> matchedRuleIds = Set.copyOf(evaluation.matchedRuleIds());
        return ruleRepository.findActiveForScope(organizationId, student.getBranch().getId()).stream()
                .filter(rule -> matchedRuleIds.contains(rule.getId()))
                .filter(rule -> rule.getAuthoritySource() == GatePolicyRuleAuthority.SCHOOL
                        && rule.getCategory() == GatePolicyRuleCategory.DISMISSAL_RESTRICTION)
                .map(GatePolicyRule::getReason)
                .filter(reason -> reason != null && !reason.isBlank())
                .findFirst()
                .orElse(null);
    }

    private void removeParentPreferenceSnapshots(
            UUID organizationId,
            UUID parentUserId,
            User parent,
            List<UUID> studentIds,
            String reason) {
        for (GatePolicyRule active : ruleRepository.findActiveForScope(
                organizationId, BranchContext.getBranchId())) {
            if (active.getAuthoritySource() != GatePolicyRuleAuthority.PARENT
                    || active.getParentUser() == null
                    || !active.getParentUser().getId().equals(parentUserId)) {
                continue;
            }
            List<GatePolicyRuleStudent> snapshots =
                    ruleStudentRepository.findAllByOrganizationIdAndRule_Id(
                            organizationId, active.getId());
            List<UUID> removedStudentIds = new ArrayList<>();
            for (UUID studentId : studentIds) {
                List<GatePolicyRuleStudent> matching = snapshots.stream()
                        .filter(row -> row.getStudentProfile().getId().equals(studentId))
                        .toList();
                if (!matching.isEmpty()) {
                    ruleStudentRepository.deleteAll(matching);
                    removedStudentIds.add(studentId);
                }
            }
            if (removedStudentIds.isEmpty()) {
                continue;
            }
            long remaining = ruleStudentRepository
                    .findAllByOrganizationIdAndRule_Id(organizationId, active.getId()).size();
            if (remaining == 0) {
                active.setStatus(GatePolicyRuleStatus.DISABLED);
                active.setUpdatedBy(parent);
                ruleRepository.save(active);
            }
            ruleHistoryRepository.save(GatePolicyRuleHistory.builder()
                    .organizationId(organizationId)
                    .rule(active)
                    .action(com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.DISABLED)
                    .actor(parent)
                    .reason(reason)
                    .afterState(Map.of(
                            "enabled", false,
                            "removedStudentIds",
                            removedStudentIds.stream().map(UUID::toString).toList()))
                    .build());
        }
    }

    private void disableExistingStudentSchoolRules(
            UUID organizationId,
            StudentProfile student,
            GatePolicyRuleCategory category) {
        for (GatePolicyRule rule : ruleRepository.findActiveForScope(
                organizationId, student.getBranch().getId())) {
            if (rule.getAuthoritySource() != GatePolicyRuleAuthority.SCHOOL
                    || rule.getCategory() != category) {
                continue;
            }
            boolean targetsStudent = targetRepository
                    .findAllByOrganizationIdAndRule_Id(organizationId, rule.getId())
                    .stream()
                    .anyMatch(target -> target.getTargetId() != null
                            && target.getTargetId().equals(student.getId()));
            if (targetsStudent) {
                rule.setStatus(GatePolicyRuleStatus.DISABLED);
                ruleRepository.save(rule);
            }
        }
    }

    private void reconciliationHistoryRepositorySave(
            GateParentRelationshipReconciliation reconciliation,
            UUID organizationId,
            com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipHistoryAction action,
            User actor,
            String reason,
            GateParentRelationshipStatus beforeStatus) {
        reconciliationHistoryRepository.save(GateParentRelationshipHistory.builder()
                .organizationId(organizationId)
                .reconciliation(reconciliation)
                .action(action)
                .actor(actor)
                .reason(reason)
                .beforeState(Map.of("status", beforeStatus.name()))
                .afterState(Map.of(
                        "status", reconciliation.getStatus().name(),
                        "resolvedParentUserId",
                        reconciliation.getResolvedParentUser() == null
                                ? null
                                : reconciliation.getResolvedParentUser().getId().toString()))
                .build());
    }

    private void auditRuleDisabled(
            GatePolicyRule rule,
            StudentProfile student,
            UUID actorUserId,
            UUID organizationId,
            String reason) {
        User actor = actorUserId == null ? null : requireActor(actorUserId, organizationId);
        ruleHistoryRepository.save(GatePolicyRuleHistory.builder()
                .organizationId(organizationId)
                .rule(rule)
                .action(com.empuci.school_mgt_system.modules.gate.enums.GatePolicyHistoryAction.DISABLED)
                .actor(actor)
                .reason(reason)
                .afterState(Map.of(
                        "studentId", student.getId().toString(),
                        "disabled", true))
                .build());
    }

    private void validateDates(GatePolicyRule rule) {
        if (rule.getEffectiveStartDate() != null
                && rule.getEffectiveEndDate() != null
                && rule.getEffectiveStartDate().isAfter(rule.getEffectiveEndDate())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Effective start date must not be after effective end date.");
        }
    }

    private void validateTarget(
            UUID organizationId,
            UUID branchId,
            GatePolicyTargetRequest target) {
        switch (target.targetType()) {
            case BRANCH -> {
                if (target.targetId() == null
                        || branchRepository.findByIdAndOrganizationId(
                                target.targetId(), organizationId).isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Branch target is invalid or outside the tenant.");
                }
            }
            case STUDENT -> {
                if (target.targetId() == null
                        || studentProfileRepository.findByIdAndBranchIdAndOrganizationId(
                                target.targetId(), branchId, organizationId).isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Student target is invalid or outside the active branch.");
                }
            }
            case GUARDIAN -> {
                if (target.targetId() == null
                        || userRepository.findByOrganizationIdAndId(
                                organizationId, target.targetId()).isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Guardian target is invalid or outside the tenant.");
                }
            }
            case CLASS -> {
                if (target.targetId() == null
                        || classesRepository.findByIdAndOrganizationId(
                                target.targetId(), organizationId).isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Class target is invalid or outside the tenant.");
                }
            }
            case SECTION -> {
                if (target.targetId() == null
                        || classSectionRepository.findByIdAndOrganizationId(
                                target.targetId(), organizationId).isEmpty()
                        || classSectionRepository.findByIdAndOrganizationId(
                                target.targetId(), organizationId)
                                .filter(section -> section.getBranch() != null
                                        && section.getBranch().getId().equals(branchId))
                                .isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Section target is invalid or outside the active branch.");
                }
            }
            case WHOLE_SCHOOL, AGE_RANGE -> {
                // Header and shape constraints handle these target types.
            }
        }
    }

    private UUID organizationId() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required.");
        }
        return organizationId;
    }

    private User requireActor(UUID actorUserId, UUID organizationId) {
        if (actorUserId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user is required.");
        }
        return userRepository.findByOrganizationIdAndId(organizationId, actorUserId)
                .filter(user -> Boolean.TRUE.equals(user.getIsActive())
                        && !Boolean.TRUE.equals(user.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "User account is unavailable."));
    }

    private String canonicalJson(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Map<?, ?> map) {
            List<String> keys = map.keySet().stream()
                    .map(Object::toString)
                    .sorted()
                    .toList();
            StringBuilder builder = new StringBuilder("{");
            for (int index = 0; index < keys.size(); index++) {
                String key = keys.get(index);
                if (index > 0) {
                    builder.append(',');
                }
                builder.append('"').append(key.replace("\\", "\\\\").replace("\"", "\\\"")).append('"')
                        .append(':')
                        .append(canonicalJson(map.get(key)));
            }
            return builder.append('}').toString();
        }
        if (value instanceof List<?> list) {
            StringBuilder builder = new StringBuilder("[");
            for (int index = 0; index < list.size(); index++) {
                if (index > 0) {
                    builder.append(',');
                }
                builder.append(canonicalJson(list.get(index)));
            }
            return builder.append(']').toString();
        }
        if (value instanceof String text) {
            return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
        }
        return value.toString();
    }

    private String fingerprint(UUID parentUserId, ParentPickupPreferenceRequest request) {
        try {
            String canonical = parentUserId + "|" + request.enabled() + "|"
                    + request.studentIds().stream().sorted().map(UUID::toString)
                    .reduce("", (left, right) -> left + "|" + right)
                    + "|" + request.effectiveStartDate() + "|" + request.effectiveEndDate()
                    + "|" + request.reason().trim()
                    + "|" + canonicalJson(request.expression());
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder output = new StringBuilder();
            for (byte value : digest) {
                output.append(String.format("%02x", value));
            }
            return output.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not fingerprint parent preference operation.", exception);
        }
    }

    private short expressionSchemaVersion(Map<String, Object> expression) {
        Object schemaVersion = expression == null ? null : expression.get("schemaVersion");
        return schemaVersion instanceof Integer integer && integer == 2 ? (short) 2 : (short) 1;
    }
}
