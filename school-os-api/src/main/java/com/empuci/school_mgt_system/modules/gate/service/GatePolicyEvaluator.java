package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyEvaluation;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRule;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleStudent;
import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleTarget;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalSuspension;
import com.empuci.school_mgt_system.modules.gate.entity.GateDismissalPolicyClass;
import com.empuci.school_mgt_system.modules.gate.entity.GateDismissalPolicyWindow;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecision;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecisionWindow;
import com.empuci.school_mgt_system.modules.gate.enums.GateParentRelationshipStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleAuthority;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleCategory;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleTargetType;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionSource;
import com.empuci.school_mgt_system.modules.gate.repository.GateParentRelationshipReconciliationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyEvaluationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleStudentRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GatePolicyRuleTargetRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyClassRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalSuspensionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GatePolicyEvaluator {
    private final GatePolicyRuleRepository ruleRepository;
    private final GatePolicyRuleTargetRepository targetRepository;
    private final GatePolicyRuleStudentRepository ruleStudentRepository;
    private final GateParentRelationshipReconciliationRepository reconciliationRepository;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final GatePolicyEvaluationRepository evaluationRepository;
    private final UserRepository userRepository;
    private final GatePolicyExpressionValidator expressionValidator;
    private final GateConfigurationRepository gateConfigurationRepository;
    private final GateDismissalPolicyClassRepository policyClassRepository;
    private final GateDismissalPolicyWindowRepository policyWindowRepository;
    private final StudentDismissalAuthorizationRepository legacyAuthorizationRepository;
    private final StudentDismissalDecisionRepository legacyDecisionRepository;
    private final StudentDismissalDecisionWindowRepository legacyDecisionWindowRepository;
    private final StudentDismissalSuspensionRepository legacySuspensionRepository;
    private final StudentDismissalPolicyEvaluator legacyEvaluator;

    @Transactional
    public Evaluation evaluate(StudentProfile student, Instant at, UUID actorUserId) {
        return evaluate(student, at, actorUserId, true);
    }

    @Transactional(readOnly = true)
    public Evaluation evaluateForDisplay(StudentProfile student, Instant at) {
        return evaluate(student, at, null, false);
    }

    @Transactional(readOnly = true)
    public boolean previewExpressionForStudent(
            StudentProfile student,
            Map<String, Object> expression,
            Instant at) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || student == null || student.getOrganization() == null
                || !organizationId.equals(student.getOrganization().getId())
                || student.getBranch() == null || student.getDateOfBirth() == null
                || Boolean.TRUE.equals(student.getIsArchived()) || at == null
                || !expressionValidator.isValid(expression)) {
            throw new IllegalArgumentException("Student or rule expression cannot be evaluated.");
        }
        ZoneId branchZone;
        try {
            branchZone = ZoneId.of(student.getBranch().getTimezone());
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("The branch timezone cannot be evaluated.");
        }
        var local = at.atZone(branchZone);
        if (student.getDateOfBirth().isAfter(local.toLocalDate())) {
            throw new IllegalArgumentException("The student date of birth cannot be evaluated.");
        }
        int age = Period.between(student.getDateOfBirth(), local.toLocalDate()).getYears();
        UUID parentUserId = resolveParentUserId(organizationId, student);
        return evaluateExpression(
                expression.get("root"),
                local.toLocalDate(),
                local.toLocalTime(),
                student.getBranch(),
                student,
                parentUserId,
                age);
    }

    private Evaluation evaluate(
            StudentProfile student, Instant at, UUID actorUserId, boolean persistEvaluation) {
        try {
            return evaluateRemediated(student, at, actorUserId, persistEvaluation);
        } catch (RuntimeException exception) {
            return failClosedSafely(
                    student,
                    actorUserId,
                    "Policy repository or evaluation failure: " + exception.getClass().getSimpleName(),
                    persistEvaluation);
        }
    }

    private Evaluation evaluateRemediated(
            StudentProfile student, Instant at, UUID actorUserId, boolean persistEvaluation) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || student == null || student.getOrganization() == null
                || !organizationId.equals(student.getOrganization().getId())
                || student.getBranch() == null || at == null) {
            return failClosed(organizationId, student, null, null,
                    "Required organization, branch or student policy data is unavailable.",
                    persistEvaluation);
        }

        Branch branch = student.getBranch();
        ZoneId branchZone;
        try {
            branchZone = branch.getTimezone() == null
                    ? null : ZoneId.of(branch.getTimezone());
        } catch (RuntimeException exception) {
            branchZone = null;
        }
        if (branchZone == null) {
            return failClosed(organizationId, student, branch, actorUserId,
                    "The branch timezone could not be evaluated.",
                    persistEvaluation);
        }

        if (Boolean.TRUE.equals(student.getIsArchived())
                || student.getDateOfBirth() == null
                || student.getDateOfBirth().isAfter(LocalDate.now(branchZone))) {
            return failClosed(organizationId, student, branch, actorUserId,
                    "The student policy record is unavailable or inactive.",
                    persistEvaluation);
        }

        UUID parentUserId = resolveParentUserId(organizationId, student);

        var local = at.atZone(branchZone);
        LocalDate localDate = local.toLocalDate();
        LocalTime localTime = local.toLocalTime();
        int age = Period.between(student.getDateOfBirth(), localDate).getYears();

        List<GatePolicyRule> rules = ruleRepository.findActiveForScope(
                organizationId, branch.getId());
        List<UUID> matchedRuleIds = new ArrayList<>();
        boolean pickupRequired = false;
        boolean restrictionMatched = false;

        for (GatePolicyRule rule : rules) {
            if (!isEffective(rule, localDate)) {
                continue;
            }
            Map<String, Object> expression = rule.getExpression();
            if (!expressionValidator.isValid(expression)) {
                if (rule.getCategory() == GatePolicyRuleCategory.DISMISSAL_RESTRICTION
                        || rule.getCategory() == GatePolicyRuleCategory.PICKUP_REQUIREMENT) {
                    return failClosed(organizationId, student, branch, actorUserId,
                            "An active policy rule could not be evaluated reliably.",
                            persistEvaluation);
                }
                continue;
            }
            if (!evaluateExpression(
                    expression.get("root"), localDate, localTime,
                    branch, student, parentUserId, age)) {
                continue;
            }

            if (rule.getAuthoritySource() == GatePolicyRuleAuthority.PARENT) {
                if (rule.getCategory() != GatePolicyRuleCategory.PICKUP_REQUIREMENT
                        || rule.getParentUser() == null
                        || !rule.getParentUser().getId().equals(parentUserId)) {
                    continue;
                }
                boolean snapshotContainsStudent = ruleStudentRepository
                        .findAllByOrganizationIdAndRule_Id(organizationId, rule.getId())
                        .stream()
                        .anyMatch(row -> row.getStudentProfile().getId().equals(student.getId()));
                if (snapshotContainsStudent) {
                    pickupRequired = true;
                    matchedRuleIds.add(rule.getId());
                }
                continue;
            }

            boolean targetMatches;
            if (rule.getExpressionSchemaVersion() != null
                    && rule.getExpressionSchemaVersion() == 2) {
                targetMatches = true;
            } else {
                targetMatches = targetMatches(
                        organizationId, branch, student, parentUserId, age,
                        targetRepository.findAllByOrganizationIdAndRule_Id(
                                organizationId, rule.getId()));
            }
            if (!targetMatches) {
                continue;
            }

            matchedRuleIds.add(rule.getId());
            if (rule.getCategory() == GatePolicyRuleCategory.PICKUP_REQUIREMENT) {
                pickupRequired = true;
            } else if (rule.getCategory() == GatePolicyRuleCategory.DISMISSAL_RESTRICTION) {
                restrictionMatched = true;
            }
        }

        GatePolicyEvaluationOutcome outcome;
        String explanation;
        if (restrictionMatched) {
            outcome = GatePolicyEvaluationOutcome.BLOCK_RESTRICTION;
            explanation = "Restricted to leave by School";
        } else if (pickupRequired) {
            outcome = GatePolicyEvaluationOutcome.REQUIRE_PICKUP;
            explanation = "A matching pickup requirement requires an authorized collector and credential.";
        } else {
            outcome = GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT;
            explanation = "No school restriction or active pickup requirement applies.";
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("branchTimezone", branch.getTimezone());
        snapshot.put("localDate", localDate.toString());
        snapshot.put("localTime", localTime.toString());
        snapshot.put("parentAccountId",
                parentUserId == null ? null : parentUserId.toString());
        snapshot.put("age", age);
        snapshot.put("pickupRequired", pickupRequired);
        snapshot.put("restrictionMatched", restrictionMatched);
        return record(organizationId, branch, student, actorUserId,
                outcome, pickupRequired, restrictionMatched, false, matchedRuleIds,
                snapshot, explanation, persistEvaluation);
    }

    private UUID resolveParentUserId(UUID organizationId, StudentProfile student) {
        List<ParentStudentMapping> mappings =
                parentMappingRepository.findAllByStudentProfileIdIn(List.of(student.getId()))
                        .stream()
                        .filter(mapping -> mapping.getParent() != null
                                && mapping.getParent().getOrganization() != null
                                && organizationId.equals(mapping.getParent().getOrganization().getId())
                                && mapping.getOrganizationId() != null
                                && organizationId.equals(mapping.getOrganizationId()))
                        .toList();
        var reconciliation = reconciliationRepository
                .findByOrganization_IdAndStudentProfile_Id(organizationId, student.getId());
        if (reconciliation.isPresent()) {
            if (reconciliation.get().getStatus() == GateParentRelationshipStatus.RESOLVED
                    && reconciliation.get().getResolvedParentUser() != null) {
                UUID resolvedParentId = reconciliation.get().getResolvedParentUser().getId();
                if (mappings.stream().anyMatch(mapping ->
                        mapping.getParent().getId().equals(resolvedParentId))) {
                    return resolvedParentId;
                }
            }
            return null;
        }
        return mappings.size() == 1 ? mappings.getFirst().getParent().getId() : null;
    }

    private Evaluation evaluateLegacyFallback(StudentProfile student, Instant at) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || student == null || student.getBranch() == null) {
            return new Evaluation(
                    GatePolicyEvaluationOutcome.FAIL_CLOSED,
                    false, false, false, true, List.of(),
                    "Required legacy policy data is unavailable.");
        }

        Branch branch = student.getBranch();
        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(branch.getId(), organizationId)
                .orElse(null);
        if (configuration == null
                || !Boolean.TRUE.equals(configuration.getActive())
                || branch.getTimezone() == null) {
            return new Evaluation(
                    GatePolicyEvaluationOutcome.FAIL_CLOSED,
                    false, false, false, true, List.of(),
                    "Legacy Gate policy or branch timezone is unavailable.");
        }

        StudentDismissalAuthorization authorization =
                legacyAuthorizationRepository
                        .findByOrganizationIdAndBranchIdAndStudentProfileId(
                                organizationId, branch.getId(), student.getId())
                        .orElse(null);

        StudentDismissalPolicyEvaluator.Policy policy =
                new StudentDismissalPolicyEvaluator.Policy(
                        Boolean.TRUE.equals(configuration.getSelfDismissalEnabled())
                                && Boolean.TRUE.equals(configuration.getActive()),
                        Boolean.TRUE.equals(configuration.getParentSelfDismissalManagementEnabled()),
                        Boolean.TRUE.equals(configuration.getSchoolSelfDismissalManagementEnabled()),
                        configuration.getSelfDismissalMinimumAge() == null
                                ? null : configuration.getSelfDismissalMinimumAge().intValue(),
                        configuration.getSelfDismissalMaximumAge() == null
                                ? null : configuration.getSelfDismissalMaximumAge().intValue(),
                        policyClassRepository.findAllByGateConfigurationId(configuration.getId())
                                .stream()
                                .map(policyClass -> policyClass.getClasses().getId())
                                .collect(Collectors.toUnmodifiableSet()),
                        policyWindowRepository.findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(
                                        configuration.getId())
                                .stream()
                                .map(window -> new StudentDismissalPolicyEvaluator.TimeWindow(
                                        DayOfWeek.of(window.getDayOfWeek()),
                                        window.getStartTime(),
                                        window.getEndTime()))
                                .toList());

        List<StudentDismissalPolicyEvaluator.Decision> decisions =
                authorization == null
                        ? List.of()
                        : legacyDecisionRepository.findAllByAuthorizationId(authorization.getId())
                                .stream()
                                .map(decision -> new StudentDismissalPolicyEvaluator.Decision(
                                        decision.getDecisionSource(),
                                        decision.getDecisionStatus(),
                                        decision.getDecidedAt() == null
                                                ? Instant.EPOCH : decision.getDecidedAt(),
                                        decision.getEffectiveStartDate(),
                                        decision.getEffectiveEndDate(),
                                        legacyDecisionWindowRepository
                                                .findAllByDecisionIdOrderByDayOfWeekAscStartTimeAsc(
                                                        decision.getId())
                                                .stream()
                                                .map(window ->
                                                        new StudentDismissalPolicyEvaluator.TimeWindow(
                                                                DayOfWeek.of(window.getDayOfWeek()),
                                                                window.getStartTime(),
                                                                window.getEndTime()))
                                                .toList()))
                                .toList();

        StudentDismissalPolicyEvaluator.Suspension suspension = null;
        if (authorization != null) {
            StudentDismissalSuspension active =
                    legacySuspensionRepository
                            .findFirstByAuthorizationIdAndStatusOrderBySuspendedAtDesc(
                                    authorization.getId(),
                                    StudentDismissalSuspension.Status.SUSPENDED)
                            .orElse(null);
            if (active != null) {
                suspension = new StudentDismissalPolicyEvaluator.Suspension(
                        true, active.getSuspendedThrough());
            }
        }

        StudentDismissalPolicyEvaluator.Evaluation legacy =
                legacyEvaluator.evaluate(new StudentDismissalPolicyEvaluator.Input(
                        branch.getTimezone(),
                        at,
                        !Boolean.TRUE.equals(student.getIsArchived()),
                        student.getDateOfBirth(),
                        student.getCurrentClassSection() == null
                                || student.getCurrentClassSection().getClasses() == null
                                ? null : student.getCurrentClassSection().getClasses().getId(),
                        policy,
                        decisions,
                        suspension));

        if (legacy.allowed()) {
            return new Evaluation(
                    GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                    true, false, false, false, List.of(),
                    legacy.explanation());
        }

        if (legacy.code() == StudentDismissalPolicyEvaluator.Code.SCHOOL_REVOKED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.SCHOOL_RESTRICTION
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.SUSPENDED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.AGE_INELIGIBLE
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.CLASS_INELIGIBLE
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.OUTSIDE_ALLOWED_DAYS
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.OUTSIDE_ALLOWED_TIME) {
            return yieldEvaluation();
        }
        if (legacy.code() == StudentDismissalPolicyEvaluator.Code.PICKUP_REQUIRED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.SELF_DISMISSAL_DISABLED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.PARENT_DISABLED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.POLICY_TIME_NOT_CONFIGURED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.DECISION_TIME_NOT_CONFIGURED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.NOT_YET_EFFECTIVE
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.EXPIRED
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.INVALID_AUTHORIZATION_STATE
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.INVALID_STUDENT
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.INVALID_EVALUATION_INPUT
                || legacy.code() == StudentDismissalPolicyEvaluator.Code.INVALID_BRANCH_TIMEZONE) {
            boolean pickupRequired = Boolean.TRUE.equals(
                    configuration.getPickupVerificationRequired());
            return new Evaluation(
                    pickupRequired
                            ? GatePolicyEvaluationOutcome.REQUIRE_PICKUP
                            : GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                    !pickupRequired,
                    pickupRequired,
                    false, false, List.of(),
                    legacy.explanation());
        }
        return new Evaluation(
                GatePolicyEvaluationOutcome.FAIL_CLOSED,
                false, false, false, true, List.of(),
                legacy.explanation());
    }

    private Evaluation yieldEvaluation() {
        return new Evaluation(
                GatePolicyEvaluationOutcome.BLOCK_RESTRICTION,
                false, false, true, false, List.of(),
                "Legacy school restriction blocks ordinary release.");
    }

    private Evaluation failClosedSafely(
            StudentProfile student,
            UUID actorUserId,
            String explanation,
            boolean persistEvaluation) {
        try {
            UUID organizationId = TenantContext.getOrganizationId();
            if (organizationId == null || student == null || student.getBranch() == null) {
                return new Evaluation(
                        GatePolicyEvaluationOutcome.FAIL_CLOSED,
                        false, false, false, true, List.of(), explanation);
            }
            return failClosed(organizationId, student, student.getBranch(),
                    actorUserId, explanation, persistEvaluation);
        } catch (RuntimeException exception) {
            return new Evaluation(
                    GatePolicyEvaluationOutcome.FAIL_CLOSED,
                    false, false, false, true, List.of(),
                    "Policy data and fail-closed audit persistence are unavailable.");
        }
    }

    private Evaluation failClosed(
            UUID organizationId,
            StudentProfile student,
            Branch branch,
            UUID actorUserId,
            String explanation,
            boolean persistEvaluation) {
        if (persistEvaluation && organizationId != null && student != null && branch != null) {
            return record(organizationId, branch, student, actorUserId,
                    GatePolicyEvaluationOutcome.FAIL_CLOSED,
                    false, false, true, List.of(),
                    Map.of("failClosed", true), explanation, true);
        }
        return new Evaluation(
                GatePolicyEvaluationOutcome.FAIL_CLOSED,
                false,
                false,
                true,
                List.of(),
                explanation);
    }

    private Evaluation record(
            UUID organizationId,
            Branch branch,
            StudentProfile student,
            UUID actorUserId,
            GatePolicyEvaluationOutcome outcome,
            boolean pickupRequired,
            boolean restrictionMatched,
            boolean failClosed,
            List<UUID> matchedRuleIds,
            Map<String, Object> snapshot,
            String explanation,
            boolean persistEvaluation) {
        boolean evaluationPersisted = false;
        if (persistEvaluation) {
            GatePolicyEvaluation evaluation = GatePolicyEvaluation.builder()
                    .organization(student.getOrganization())
                    .branch(branch)
                    .studentProfile(student)
                    .actor(actorUserId == null ? null :
                            userRepository.findById(actorUserId)
                                    .filter(user -> user.getOrganization() != null
                                            && organizationId.equals(user.getOrganization().getId())
                                            && Boolean.TRUE.equals(user.getIsActive())
                                            && !Boolean.TRUE.equals(user.getIsArchived()))
                                    .orElse(null))
                    .outcome(outcome)
                    .pickupRequired(pickupRequired)
                    .restrictionMatched(restrictionMatched)
                    .failClosed(failClosed)
                    .matchedRuleIds(new ArrayList<>(matchedRuleIds))
                    .policySnapshot(snapshot)
                    .explanation(explanation)
                    .build();
            evaluationRepository.saveAndFlush(evaluation);
            evaluationPersisted = true;
        }
        return new Evaluation(
                outcome,
                outcome == GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                pickupRequired,
                restrictionMatched,
                failClosed,
                new ArrayList<>(matchedRuleIds),
                explanation,
                evaluationPersisted);
    }

    private boolean isEffective(GatePolicyRule rule, LocalDate date) {
        return (rule.getEffectiveStartDate() == null
                || !date.isBefore(rule.getEffectiveStartDate()))
                && (rule.getEffectiveEndDate() == null
                || !date.isAfter(rule.getEffectiveEndDate()));
    }

    private boolean targetMatches(
            UUID organizationId,
            Branch branch,
            StudentProfile student,
            UUID parentUserId,
            int age,
            List<GatePolicyRuleTarget> targets) {
        if (targets.isEmpty()) {
            return false;
        }
        for (GatePolicyRuleTarget target : targets) {
            if (target.getOrganizationId() == null
                    || !target.getOrganizationId().equals(organizationId)) {
                return false;
            }
            if (target.getTargetType() == GatePolicyRuleTargetType.WHOLE_SCHOOL) {
                return true;
            }
            if (target.getTargetType() == GatePolicyRuleTargetType.BRANCH
                    && target.getTargetId() != null
                    && target.getTargetId().equals(branch.getId())) {
                return true;
            }
            if (target.getTargetType() == GatePolicyRuleTargetType.STUDENT
                    && target.getTargetId() != null
                    && target.getTargetId().equals(student.getId())) {
                return true;
            }
            if (target.getTargetType() == GatePolicyRuleTargetType.GUARDIAN
                    && target.getTargetId() != null
                    && target.getTargetId().equals(parentUserId)) {
                return true;
            }
            if (target.getTargetType() == GatePolicyRuleTargetType.CLASS
                    && student.getCurrentClassSection() != null
                    && student.getCurrentClassSection().getClasses() != null
                    && target.getTargetId() != null
                    && target.getTargetId().equals(
                            student.getCurrentClassSection().getClasses().getId())) {
                return true;
            }
            if (target.getTargetType() == GatePolicyRuleTargetType.SECTION
                    && student.getCurrentClassSection() != null
                    && target.getTargetId() != null
                    && target.getTargetId().equals(student.getCurrentClassSection().getId())) {
                return true;
            }
            if (target.getTargetType() == GatePolicyRuleTargetType.AGE_RANGE
                    && (target.getMinimumAge() == null
                    || age >= target.getMinimumAge())
                    && (target.getMaximumAge() == null
                    || age <= target.getMaximumAge())) {
                return true;
            }
        }
        return false;
    }

    private boolean evaluateExpression(
            Object root,
            LocalDate date,
            LocalTime time,
            Branch branch,
            StudentProfile student,
            UUID parentUserId,
            int age) {
        if (!(root instanceof Map<?, ?> node)) {
            return false;
        }
        if (node.containsKey("op")) {
            Object operator = node.get("op");
            Object childrenValue = node.get("children");
            if (!(childrenValue instanceof List<?> children)) {
                return false;
            }
            if ("AND".equals(operator)) {
                for (Object child : children) {
                    if (!evaluateExpression(child, date, time,
                            branch, student, parentUserId, age)) {
                        return false;
                    }
                }
                return true;
            }
            if ("OR".equals(operator)) {
                for (Object child : children) {
                    if (evaluateExpression(child, date, time,
                            branch, student, parentUserId, age)) {
                        return true;
                    }
                }
                return false;
            }
            return false;
        }
        Object type = node.get("type");
        if ("WHOLE_SCHOOL".equals(type)) {
            return true;
        }
        if ("BRANCH".equals(type) && node.get("id") instanceof String id) {
            try {
                return UUID.fromString(id).equals(branch.getId());
            } catch (RuntimeException exception) {
                return false;
            }
        }
        if ("CLASS".equals(type) && node.get("id") instanceof String id
                && student.getCurrentClassSection() != null
                && student.getCurrentClassSection().getClasses() != null) {
            try {
                return UUID.fromString(id).equals(
                        student.getCurrentClassSection().getClasses().getId());
            } catch (RuntimeException exception) {
                return false;
            }
        }
        if ("SECTION".equals(type) && node.get("id") instanceof String id
                && student.getCurrentClassSection() != null) {
            try {
                return UUID.fromString(id).equals(student.getCurrentClassSection().getId());
            } catch (RuntimeException exception) {
                return false;
            }
        }
        if ("STUDENT".equals(type) && node.get("id") instanceof String id) {
            try {
                return UUID.fromString(id).equals(student.getId());
            } catch (RuntimeException exception) {
                return false;
            }
        }
        if ("GUARDIAN".equals(type) && node.get("id") instanceof String id
                && parentUserId != null) {
            try {
                return UUID.fromString(id).equals(parentUserId);
            } catch (RuntimeException exception) {
                return false;
            }
        }
        if ("AGE_RANGE".equals(type)) {
            Integer minimum = node.get("min") instanceof Integer value ? value : null;
            Integer maximum = node.get("max") instanceof Integer value ? value : null;
            return (minimum == null || age >= minimum)
                    && (maximum == null || age <= maximum);
        }
        if ("WEEKDAY".equals(type) && node.get("values") instanceof List<?> values) {
            int weekday = date.getDayOfWeek().getValue();
            for (Object value : values) {
                if (value instanceof Integer integer && integer == weekday) {
                    return true;
                }
            }
            return false;
        }
        if ("SPECIFIC_DATE".equals(type) && node.get("date") instanceof String dateText) {
            try {
                return date.equals(LocalDate.parse(dateText));
            } catch (RuntimeException exception) {
                return false;
            }
        }
        if ("DATE_RANGE".equals(type)
                && node.get("start") instanceof String startText
                && node.get("end") instanceof String endText) {
            try {
                LocalDate start = LocalDate.parse(startText);
                LocalDate end = LocalDate.parse(endText);
                return !date.isBefore(start) && !date.isAfter(end);
            } catch (RuntimeException exception) {
                return false;
            }
        }
        if ("TIME_RANGE".equals(type)
                && node.get("start") instanceof String startText
                && node.get("end") instanceof String endText) {
            try {
                LocalTime start = LocalTime.parse(startText);
                LocalTime end = LocalTime.parse(endText);
                if (!start.equals(end) && end.isBefore(start)) {
                    return !time.isBefore(start) || time.isBefore(end);
                }
                return !time.isBefore(start) && time.isBefore(end);
            } catch (RuntimeException exception) {
                return false;
            }
        }
        return false;
    }

    public record Evaluation(
            GatePolicyEvaluationOutcome outcome,
            boolean allowIndependent,
            boolean pickupRequired,
            boolean restrictionMatched,
            boolean failClosed,
            List<UUID> matchedRuleIds,
            String explanation,
            boolean evaluationPersisted) {
        public Evaluation(
                GatePolicyEvaluationOutcome outcome,
                boolean allowIndependent,
                boolean pickupRequired,
                boolean restrictionMatched,
                boolean failClosed,
                List<UUID> matchedRuleIds,
                String explanation) {
            this(outcome, allowIndependent, pickupRequired, restrictionMatched,
                    failClosed, matchedRuleIds, explanation, false);
        }

        public Evaluation(
                GatePolicyEvaluationOutcome outcome,
                boolean allowIndependent,
                boolean pickupRequired,
                boolean restrictionMatched,
                List<UUID> matchedRuleIds,
                String explanation) {
            this(outcome, allowIndependent, pickupRequired, restrictionMatched,
                    outcome == GatePolicyEvaluationOutcome.FAIL_CLOSED,
                    matchedRuleIds, explanation, false);
        }
    }
}
