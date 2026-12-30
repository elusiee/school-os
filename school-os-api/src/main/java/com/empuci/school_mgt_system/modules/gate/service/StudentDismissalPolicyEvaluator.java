package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionSource;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionStatus;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class StudentDismissalPolicyEvaluator {
    /**
     * Evaluates the actual instant in the branch timezone. Repeated DST wall-clock times are both
     * subject to the configured local window; nonexistent wall-clock times cannot be observed.
     */
    public Evaluation evaluate(Input input) {
        if (input == null || input.at() == null) {
            return Evaluation.denied(Code.INVALID_EVALUATION_INPUT, "A dismissal time is required.");
        }

        final ZoneId branchZone;
        try {
            branchZone = ZoneId.of(input.branchTimeZone());
        } catch (DateTimeException | NullPointerException exception) {
            return Evaluation.denied(Code.INVALID_BRANCH_TIMEZONE, "The branch timezone is not configured correctly.");
        }

        var localDismissal = input.at().atZone(branchZone);
        LocalDate localDate = localDismissal.toLocalDate();
        LocalTime localTime = localDismissal.toLocalTime();

        if (!input.studentActive() || input.dateOfBirth() == null || input.dateOfBirth().isAfter(localDate)) {
            return Evaluation.denied(Code.INVALID_STUDENT, "The student is not currently eligible for Gate dismissal.");
        }

        if (input.suspension() != null
                && input.suspension().active()
                && (input.suspension().suspendedThrough() == null
                || !localDate.isAfter(input.suspension().suspendedThrough()))) {
            return Evaluation.denied(Code.SUSPENDED, "Independent dismissal is temporarily suspended by the school.");
        }

        Map<StudentDismissalDecisionSource, Decision> decisions = new EnumMap<>(StudentDismissalDecisionSource.class);
        for (Decision decision : input.decisions()) {
            if (decisions.putIfAbsent(decision.source(), decision) != null) {
                return Evaluation.denied(Code.INVALID_AUTHORIZATION_STATE, "The student's dismissal decisions require review.");
            }
        }

        Decision school = decisions.get(StudentDismissalDecisionSource.SCHOOL);
        if (school != null && school.status() == StudentDismissalDecisionStatus.REVOKED) {
            return Evaluation.denied(Code.SCHOOL_REVOKED, "The school has revoked independent dismissal.");
        }
        if (school != null && school.status() == StudentDismissalDecisionStatus.DISABLED) {
            return Evaluation.denied(Code.SCHOOL_RESTRICTION, "The school has restricted independent dismissal.");
        }

        Decision parent = decisions.get(StudentDismissalDecisionSource.PARENT);
        if (parent != null
                && parent.status() != StudentDismissalDecisionStatus.ENABLED
                && (school == null
                || school.status() != StudentDismissalDecisionStatus.ENABLED
                || !school.decidedAt().isAfter(parent.decidedAt()))) {
            return Evaluation.denied(Code.PARENT_DISABLED, "The parent has disabled independent dismissal.");
        }

        Policy policy = input.policy();
        if (policy == null || !policy.enabled()) {
            return Evaluation.denied(Code.SELF_DISMISSAL_DISABLED, "Independent dismissal is disabled by school policy.");
        }

        int age = Period.between(input.dateOfBirth(), localDate).getYears();
        if ((policy.minimumAge() != null && age < policy.minimumAge())
                || (policy.maximumAge() != null && age > policy.maximumAge())) {
            return Evaluation.denied(Code.AGE_INELIGIBLE, "The student does not meet the school's age eligibility policy.");
        }
        if (!policy.eligibleClassIds().isEmpty()
                && (input.currentClassId() == null || !policy.eligibleClassIds().contains(input.currentClassId()))) {
            return Evaluation.denied(Code.CLASS_INELIGIBLE, "The student's current class is not eligible for independent dismissal.");
        }

        List<Decision> applicableGrants = new ArrayList<>(2);
        if (school != null
                && school.status() == StudentDismissalDecisionStatus.ENABLED
                && policy.schoolManagementEnabled()) {
            applicableGrants.add(school);
        }
        if (parent != null
                && parent.status() == StudentDismissalDecisionStatus.ENABLED
                && policy.parentManagementEnabled()) {
            applicableGrants.add(parent);
        }

        if (applicableGrants.isEmpty()) {
            return Evaluation.denied(Code.PICKUP_REQUIRED, "An active student-level independent dismissal authorization is required.");
        }

        List<Decision> effectiveGrants = applicableGrants.stream()
                .filter(decision -> isWithinEffectiveDates(decision, localDate))
                .toList();
        if (effectiveGrants.isEmpty()) {
            boolean futureGrant = applicableGrants.stream()
                    .anyMatch(decision -> decision.effectiveStartDate() != null
                            && localDate.isBefore(decision.effectiveStartDate()));
            return futureGrant
                    ? Evaluation.denied(Code.NOT_YET_EFFECTIVE, "The independent dismissal authorization is not yet effective.")
                    : Evaluation.denied(Code.EXPIRED, "The independent dismissal authorization has expired.");
        }

        if (policy.windows().isEmpty()) {
            return Evaluation.denied(Code.POLICY_TIME_NOT_CONFIGURED, "The school has not configured permitted dismissal times.");
        }
        if (!matchesWindows(policy.windows(), localDismissal.getDayOfWeek(), localTime)) {
            return Evaluation.denied(
                    hasWindowForDay(policy.windows(), localDismissal.getDayOfWeek())
                            ? Code.OUTSIDE_ALLOWED_TIME
                            : Code.OUTSIDE_ALLOWED_DAYS,
                    "Dismissal is outside the days and times permitted by school policy."
            );
        }

        for (Decision grant : effectiveGrants) {
            if (grant.windows().isEmpty()) {
                return Evaluation.denied(Code.DECISION_TIME_NOT_CONFIGURED, "The authorization has no permitted dismissal times.");
            }
            if (!matchesWindows(grant.windows(), localDismissal.getDayOfWeek(), localTime)) {
                return Evaluation.denied(
                        hasWindowForDay(grant.windows(), localDismissal.getDayOfWeek())
                                ? Code.OUTSIDE_ALLOWED_TIME
                                : Code.OUTSIDE_ALLOWED_DAYS,
                        "Dismissal is outside the days and times permitted by the active authorization."
                );
            }
        }

        return Evaluation.allowed("The student is authorized to leave independently; staff must still confirm and record departure.");
    }

    private boolean isWithinEffectiveDates(Decision decision, LocalDate date) {
        return (decision.effectiveStartDate() == null || !date.isBefore(decision.effectiveStartDate()))
                && (decision.effectiveEndDate() == null || !date.isAfter(decision.effectiveEndDate()));
    }

    private boolean matchesWindows(List<TimeWindow> windows, DayOfWeek day, LocalTime time) {
        return windows.stream().anyMatch(window -> window.dayOfWeek() == day
                && !time.isBefore(window.startInclusive())
                && time.isBefore(window.endExclusive()));
    }

    private boolean hasWindowForDay(List<TimeWindow> windows, DayOfWeek day) {
        return windows.stream().anyMatch(window -> window.dayOfWeek() == day);
    }

    public enum Code {
        ALLOWED_TO_LEAVE,
        INVALID_EVALUATION_INPUT,
        INVALID_BRANCH_TIMEZONE,
        INVALID_STUDENT,
        STUDENT_CARD_REQUIRED,
        NOT_ON_CAMPUS,
        INVALID_AUTHORIZATION_STATE,
        SELF_DISMISSAL_DISABLED,
        SUSPENDED,
        AGE_INELIGIBLE,
        CLASS_INELIGIBLE,
        SCHOOL_REVOKED,
        SCHOOL_RESTRICTION,
        PARENT_DISABLED,
        PICKUP_REQUIRED,
        NOT_YET_EFFECTIVE,
        EXPIRED,
        POLICY_TIME_NOT_CONFIGURED,
        DECISION_TIME_NOT_CONFIGURED,
        OUTSIDE_ALLOWED_DAYS,
        OUTSIDE_ALLOWED_TIME
    }

    public record Evaluation(boolean allowed, Code code, String explanation) {
        private static Evaluation allowed(String explanation) {
            return new Evaluation(true, Code.ALLOWED_TO_LEAVE, explanation);
        }

        private static Evaluation denied(Code code, String explanation) {
            return new Evaluation(false, code, explanation);
        }
    }

    public record TimeWindow(DayOfWeek dayOfWeek, LocalTime startInclusive, LocalTime endExclusive) {
        public TimeWindow {
            if (dayOfWeek == null || startInclusive == null || endExclusive == null
                    || !startInclusive.isBefore(endExclusive)) {
                throw new IllegalArgumentException("Dismissal time windows must be same-day and start before end.");
            }
        }
    }

    public record Policy(
            boolean enabled,
            boolean parentManagementEnabled,
            boolean schoolManagementEnabled,
            Integer minimumAge,
            Integer maximumAge,
            Set<UUID> eligibleClassIds,
            List<TimeWindow> windows
    ) {
        public Policy {
            eligibleClassIds = eligibleClassIds == null ? Set.of() : Set.copyOf(eligibleClassIds);
            windows = windows == null ? List.of() : List.copyOf(windows);
            if ((minimumAge != null && (minimumAge < 0 || minimumAge > 120))
                    || (maximumAge != null && (maximumAge < 0 || maximumAge > 120))
                    || (minimumAge != null && maximumAge != null && minimumAge > maximumAge)) {
                throw new IllegalArgumentException("The age eligibility range is invalid.");
            }
        }
    }

    public record Decision(
            StudentDismissalDecisionSource source,
            StudentDismissalDecisionStatus status,
            Instant decidedAt,
            LocalDate effectiveStartDate,
            LocalDate effectiveEndDate,
            List<TimeWindow> windows
    ) {
        public Decision {
            if (source == null || status == null || decidedAt == null
                    || (effectiveStartDate != null && effectiveEndDate != null
                    && effectiveStartDate.isAfter(effectiveEndDate))) {
                throw new IllegalArgumentException("The dismissal decision is invalid.");
            }
            windows = windows == null ? List.of() : List.copyOf(windows);
        }
    }

    public record Suspension(boolean active, LocalDate suspendedThrough) {
    }

    public record Input(
            String branchTimeZone,
            Instant at,
            boolean studentActive,
            LocalDate dateOfBirth,
            UUID currentClassId,
            Policy policy,
            List<Decision> decisions,
            Suspension suspension
    ) {
        public Input {
            decisions = decisions == null ? List.of() : List.copyOf(decisions);
        }
    }
}
