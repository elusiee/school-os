package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssessmentCheckInWindowTest {

    @Test
    void derivesInclusiveCheckInWindowUsingTheBranchTimezoneAndDefaults() {
        AssessmentSession session = session("Africa/Accra");

        var window = AssessmentCheckInWindow.forSession(session);

        assertThat(window.opensAt()).isEqualTo(
                session.getAssessmentDate().atTime(session.getStartTime()).minusMinutes(30)
                        .atZone(ZoneId.of("Africa/Accra")).toOffsetDateTime());
        assertThat(window.closesAt()).isEqualTo(
                session.getAssessmentDate().atTime(session.getStartTime()).plusMinutes(15)
                        .atZone(ZoneId.of("Africa/Accra")).toOffsetDateTime());
        AssessmentCheckInWindow.requireOpen(session, window.opensAt());
        AssessmentCheckInWindow.requireOpen(session, window.closesAt());
    }

    @Test
    void rejectsCheckInBeforeOpenOrAfterLateArrivalCutoff() {
        AssessmentSession session = session("UTC");
        var window = AssessmentCheckInWindow.forSession(session);

        assertThatThrownBy(() -> AssessmentCheckInWindow.requireOpen(
                session, window.opensAt().minusNanos(1)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("outside the configured");
        assertThatThrownBy(() -> AssessmentCheckInWindow.requireOpen(
                session, window.closesAt().plusNanos(1)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("outside the configured");
    }

    @Test
    void rejectsAmbiguousOrNonexistentLocalStartTimes() {
        AssessmentSession session = session("America/New_York");
        session.setAssessmentDate(LocalDate.of(2026, 11, 1));
        session.setStartTime(LocalTime.of(1, 30));

        assertThatThrownBy(() -> AssessmentCheckInWindow.forSession(session))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ambiguous");

        session.setAssessmentDate(LocalDate.of(2026, 3, 8));
        session.setStartTime(LocalTime.of(2, 30));
        assertThatThrownBy(() -> AssessmentCheckInWindow.forSession(session))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ambiguous");
    }

    private AssessmentSession session(String timezone) {
        Branch branch = new Branch();
        branch.setTimezone(timezone);
        Assessment assessment = new Assessment();
        assessment.setBranch(branch);
        AssessmentVersion version = new AssessmentVersion();
        version.setAssessment(assessment);
        return AssessmentSession.builder()
                .version(version)
                .assessmentDate(LocalDate.of(2026, 6, 12))
                .startTime(LocalTime.of(9, 0))
                .endTime(LocalTime.of(10, 0))
                .build();
    }
}
