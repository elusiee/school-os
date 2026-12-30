package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionSource;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionStatus;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudentDismissalPolicyEvaluatorTest {
    private final StudentDismissalPolicyEvaluator evaluator = new StudentDismissalPolicyEvaluator();
    private static final UUID ELIGIBLE_CLASS = UUID.randomUUID();

    @Test
    void requiresAnExplicitDecisionAndAnEnabledBranchPolicy() {
        Input input = input(
                Instant.parse("2026-01-05T14:00:00Z"),
                policy(false, true, true, null, null, Set.of(), List.of(monday(13, 16))),
                List.of()
        );

        assertThat(evaluator.evaluate(input).code()).isEqualTo(Code.SELF_DISMISSAL_DISABLED);

        input = input(
                Instant.parse("2026-01-05T14:00:00Z"),
                policy(true, true, true, null, null, Set.of(), List.of(monday(13, 16))),
                List.of()
        );
        assertThat(evaluator.evaluate(input).code()).isEqualTo(Code.PICKUP_REQUIRED);
    }

    @Test
    void appliesInclusiveDatesSelectedWeekdaysAndStartInclusiveEndExclusiveTimes() {
        Policy policy = policy(true, true, true, null, null, Set.of(), List.of(monday(13, 16)));
        Decision grant = enabled(StudentDismissalDecisionSource.PARENT, date(2026, 1, 5), date(2026, 1, 5),
                List.of(monday(13, 16)), "2026-01-01T00:00:00Z");

        assertThat(evaluator.evaluate(input(Instant.parse("2026-01-05T13:00:00Z"), policy, List.of(grant))).allowed())
                .isTrue();
        assertThat(evaluator.evaluate(input(Instant.parse("2026-01-05T16:00:00Z"), policy, List.of(grant))).code())
                .isEqualTo(Code.OUTSIDE_ALLOWED_TIME);
        Decision unrestrictedDates = enabled(StudentDismissalDecisionSource.PARENT, null, null,
                List.of(monday(13, 16)), "2026-01-01T00:00:00Z");
        assertThat(evaluator.evaluate(input(Instant.parse("2026-01-06T14:00:00Z"), policy, List.of(unrestrictedDates))).code())
                .isEqualTo(Code.OUTSIDE_ALLOWED_DAYS);
        assertThat(evaluator.evaluate(input(Instant.parse("2026-01-06T14:00:00Z"), policy, List.of(
                enabled(StudentDismissalDecisionSource.PARENT, date(2026, 1, 7), null,
                        List.of(monday(13, 16)), "2026-01-01T00:00:00Z")
        ))).code()).isEqualTo(Code.NOT_YET_EFFECTIVE);
        assertThat(evaluator.evaluate(input(Instant.parse("2026-01-05T14:00:00Z"), policy, List.of(
                enabled(StudentDismissalDecisionSource.PARENT, null, date(2026, 1, 4),
                        List.of(monday(13, 16)), "2026-01-01T00:00:00Z")
        ))).code()).isEqualTo(Code.EXPIRED);
    }

    @Test
    void usesBranchLocalDateAndTimeIncludingDstTransitions() {
        Policy springPolicy = policy(true, true, true, null, null, Set.of(),
                List.of(window(DayOfWeek.SUNDAY, 2, 0, 3, 0)));
        Decision springGrant = enabled(StudentDismissalDecisionSource.PARENT, null, null,
                List.of(window(DayOfWeek.SUNDAY, 2, 0, 3, 0)), "2026-01-01T00:00:00Z");
        Input springInput = new Input(
                "America/New_York",
                Instant.parse("2026-03-08T07:30:00Z"),
                true,
                date(2010, 3, 8),
                null,
                springPolicy,
                List.of(springGrant),
                null
        );
        assertThat(evaluator.evaluate(springInput).code()).isEqualTo(Code.OUTSIDE_ALLOWED_TIME);

        Policy fallPolicy = policy(true, true, true, null, null, Set.of(),
                List.of(window(DayOfWeek.SUNDAY, 1, 0, 2, 0)));
        Decision fallGrant = enabled(StudentDismissalDecisionSource.PARENT, null, null,
                List.of(window(DayOfWeek.SUNDAY, 1, 0, 2, 0)), "2026-01-01T00:00:00Z");
        Input firstRepeatedTime = new Input(
                "America/New_York",
                Instant.parse("2026-11-01T05:30:00Z"),
                true,
                date(2010, 11, 1),
                null,
                fallPolicy,
                List.of(fallGrant),
                null
        );
        Input secondRepeatedTime = new Input(
                "America/New_York",
                Instant.parse("2026-11-01T06:30:00Z"),
                true,
                date(2010, 11, 1),
                null,
                fallPolicy,
                List.of(fallGrant),
                null
        );
        assertThat(evaluator.evaluate(firstRepeatedTime).allowed()).isTrue();
        assertThat(evaluator.evaluate(secondRepeatedTime).allowed()).isTrue();
    }

    @Test
    void appliesAgeOnBranchLocalBirthdayAndCurrentClassEligibility() {
        Policy policy = policy(true, true, true, 16, 18, Set.of(ELIGIBLE_CLASS), List.of(monday(13, 16)));
        Decision grant = enabled(StudentDismissalDecisionSource.PARENT, null, null,
                List.of(monday(13, 16)), "2026-01-01T00:00:00Z");
        Input birthday = new Input(
                "UTC",
                Instant.parse("2026-01-05T14:00:00Z"),
                true,
                date(2010, 1, 5),
                ELIGIBLE_CLASS,
                policy,
                List.of(grant),
                null
        );

        assertThat(evaluator.evaluate(birthday).allowed()).isTrue();
        assertThat(evaluator.evaluate(new Input(
                birthday.branchTimeZone(), birthday.at(), birthday.studentActive(),
                date(2010, 1, 6), birthday.currentClassId(), policy, List.of(grant), null
        )).code()).isEqualTo(Code.AGE_INELIGIBLE);
        assertThat(evaluator.evaluate(new Input(
                birthday.branchTimeZone(), birthday.at(), birthday.studentActive(),
                birthday.dateOfBirth(), UUID.randomUUID(), policy, List.of(grant), null
        )).code()).isEqualTo(Code.CLASS_INELIGIBLE);
        assertThat(evaluator.evaluate(new Input(
                birthday.branchTimeZone(), birthday.at(), birthday.studentActive(),
                birthday.dateOfBirth(), null, policy, List.of(grant), null
        )).code()).isEqualTo(Code.CLASS_INELIGIBLE);
    }

    @Test
    void schoolRestrictionsAndActiveSuspensionsOverrideParentConfiguration() {
        Policy policy = policy(true, true, true, null, null, Set.of(), List.of(monday(13, 16)));
        Decision parentGrant = enabled(StudentDismissalDecisionSource.PARENT, null, null,
                List.of(monday(13, 16)), "2026-01-01T00:00:00Z");
        Decision schoolRestriction = new Decision(
                StudentDismissalDecisionSource.SCHOOL,
                StudentDismissalDecisionStatus.DISABLED,
                Instant.parse("2026-01-02T00:00:00Z"),
                null,
                null,
                List.of()
        );

        assertThat(evaluator.evaluate(input(
                Instant.parse("2026-01-05T14:00:00Z"), policy, List.of(parentGrant, schoolRestriction)
        )).code()).isEqualTo(Code.SCHOOL_RESTRICTION);
        assertThat(evaluator.evaluate(new Input(
                "UTC",
                Instant.parse("2026-01-05T14:00:00Z"),
                true,
                date(2010, 1, 1),
                null,
                policy,
                List.of(parentGrant),
                new Suspension(true, date(2026, 1, 5))
        )).code()).isEqualTo(Code.SUSPENDED);
        assertThat(evaluator.evaluate(new Input(
                "UTC",
                Instant.parse("2026-01-12T14:00:00Z"),
                true,
                date(2010, 1, 1),
                null,
                policy,
                List.of(parentGrant),
                new Suspension(true, date(2026, 1, 5))
        )).allowed()).isTrue();
    }

    @Test
    void explicitSchoolRestrictionsRemainVisibleWhenBranchSelfDismissalIsDisabled() {
        Decision schoolRestriction = new Decision(
                StudentDismissalDecisionSource.SCHOOL,
                StudentDismissalDecisionStatus.DISABLED,
                Instant.parse("2026-01-02T00:00:00Z"),
                null,
                null,
                List.of()
        );

        assertThat(evaluator.evaluate(input(
                Instant.parse("2026-01-05T14:00:00Z"),
                policy(false, true, true, null, null, Set.of(), List.of()),
                List.of(schoolRestriction)
        )).code()).isEqualTo(Code.SCHOOL_RESTRICTION);
    }

    @Test
    void newerSchoolGrantMaySupersedeOnlyAnOlderParentDisable() {
        Policy policy = policy(true, true, true, null, null, Set.of(), List.of(monday(13, 16)));
        Decision parentDisable = new Decision(
                StudentDismissalDecisionSource.PARENT,
                StudentDismissalDecisionStatus.DISABLED,
                Instant.parse("2026-01-03T00:00:00Z"),
                null,
                null,
                List.of()
        );
        Decision olderSchoolGrant = enabled(StudentDismissalDecisionSource.SCHOOL, null, null,
                List.of(monday(13, 16)), "2026-01-02T00:00:00Z");
        Decision newerSchoolGrant = enabled(StudentDismissalDecisionSource.SCHOOL, null, null,
                List.of(monday(13, 16)), "2026-01-04T00:00:00Z");

        assertThat(evaluator.evaluate(input(
                Instant.parse("2026-01-05T14:00:00Z"), policy, List.of(parentDisable, olderSchoolGrant)
        )).code()).isEqualTo(Code.PARENT_DISABLED);
        assertThat(evaluator.evaluate(input(
                Instant.parse("2026-01-05T14:00:00Z"), policy, List.of(parentDisable, newerSchoolGrant)
        )).allowed()).isTrue();
    }

    @Test
    void simultaneousParentAndSchoolGrantsApplyTheIntersectionOfTheirSchedules() {
        Policy policy = policy(true, true, true, null, null, Set.of(), List.of(monday(13, 16)));
        Decision parentGrant = enabled(StudentDismissalDecisionSource.PARENT, null, null,
                List.of(monday(13, 15)), "2026-01-01T00:00:00Z");
        Decision schoolGrant = enabled(StudentDismissalDecisionSource.SCHOOL, null, null,
                List.of(monday(14, 16)), "2026-01-02T00:00:00Z");

        assertThat(evaluator.evaluate(input(
                Instant.parse("2026-01-05T14:30:00Z"), policy, List.of(parentGrant, schoolGrant)
        )).allowed()).isTrue();
        assertThat(evaluator.evaluate(input(
                Instant.parse("2026-01-05T15:30:00Z"), policy, List.of(parentGrant, schoolGrant)
        )).code()).isEqualTo(Code.OUTSIDE_ALLOWED_TIME);
    }

    @Test
    void rejectsMalformedWindowsInvalidTimezoneAndInactiveStudent() {
        assertThatThrownBy(() -> new TimeWindow(
                DayOfWeek.MONDAY, LocalTime.of(23, 0), LocalTime.of(1, 0)
        )).isInstanceOf(IllegalArgumentException.class);
        assertThat(evaluator.evaluate(new Input(
                "Mars/Olympus", Instant.parse("2026-01-05T14:00:00Z"), true, date(2010, 1, 1),
                null, null, List.of(), null
        )).code()).isEqualTo(Code.INVALID_BRANCH_TIMEZONE);
        assertThat(evaluator.evaluate(new Input(
                "UTC", Instant.parse("2026-01-05T14:00:00Z"), false, date(2010, 1, 1),
                null, null, List.of(), null
        )).code()).isEqualTo(Code.INVALID_STUDENT);
    }

    private Input input(Instant at, Policy policy, List<Decision> decisions) {
        return new Input("UTC", at, true, date(2010, 1, 1), null, policy, decisions, null);
    }

    private static Policy policy(
            boolean enabled,
            boolean parentEnabled,
            boolean schoolEnabled,
            Integer minimumAge,
            Integer maximumAge,
            Set<UUID> eligibleClasses,
            List<TimeWindow> windows
    ) {
        return new Policy(enabled, parentEnabled, schoolEnabled, minimumAge, maximumAge, eligibleClasses, windows);
    }

    private static Decision enabled(
            StudentDismissalDecisionSource source,
            LocalDate start,
            LocalDate end,
            List<TimeWindow> windows,
            String decidedAt
    ) {
        return new Decision(
                source,
                StudentDismissalDecisionStatus.ENABLED,
                Instant.parse(decidedAt),
                start,
                end,
                windows
        );
    }

    private static TimeWindow monday(int startHour, int endHour) {
        return window(DayOfWeek.MONDAY, startHour, 0, endHour, 0);
    }

    private static TimeWindow window(DayOfWeek day, int startHour, int startMinute, int endHour, int endMinute) {
        return new TimeWindow(
                day,
                LocalTime.of(startHour, startMinute),
                LocalTime.of(endHour, endMinute)
        );
    }

    private static LocalDate date(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }
}
