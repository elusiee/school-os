package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;

public final class AssessmentCheckInWindow {

    private AssessmentCheckInWindow() {
    }

    public record Window(OffsetDateTime opensAt, OffsetDateTime closesAt) {
    }

    public static Window forSession(AssessmentSession session) {
        Branch branch = session.getVersion().getAssessment().getBranch();
        String timezone = branch == null || branch.getTimezone() == null || branch.getTimezone().isBlank()
                ? "UTC" : branch.getTimezone();
        ZoneId zone;
        try {
            zone = ZoneId.of(timezone);
        } catch (DateTimeException exception) {
            throw new IllegalStateException("Assessment branch has an invalid timezone.", exception);
        }

        LocalDateTime localStart = LocalDateTime.of(session.getAssessmentDate(), session.getStartTime());
        List<ZoneOffset> offsets = zone.getRules().getValidOffsets(localStart);
        if (offsets.size() != 1) {
            throw new ConflictException(
                    "The scheduled start time is ambiguous in the branch timezone; update the session time.");
        }
        ZonedDateTime startsAt = ZonedDateTime.ofStrict(localStart, offsets.getFirst(), zone);
        int opensBefore = session.getCheckInOpensMinutesBefore() == null
                ? 30 : session.getCheckInOpensMinutesBefore();
        int lateAfter = session.getLateCheckInMinutesAfter() == null
                ? 15 : session.getLateCheckInMinutesAfter();
        return new Window(
                startsAt.minusMinutes(opensBefore).toOffsetDateTime(),
                startsAt.plusMinutes(lateAfter).toOffsetDateTime());
    }

    public static void requireOpen(AssessmentSession session, OffsetDateTime now) {
        Window window = forSession(session);
        if (now.isBefore(window.opensAt()) || now.isAfter(window.closesAt())) {
            throw new ConflictException("Candidate check-in is outside the configured check-in window.");
        }
    }
}
