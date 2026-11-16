package com.empuci.school_mgt_system.modules.academic.scheduling.validation;

import java.time.Duration;
import java.time.LocalTime;

/**
 * Pure scheduling comparisons shared by the timetable and assessment validators.
 * Overlap rules are deliberately half-open: 08:00-09:00 and 09:00-10:00 do not clash.
 */
public final class ScheduleRules {

    private ScheduleRules() {
    }

    public static boolean timeRangesOverlap(LocalTime startA, LocalTime endA,
                                            LocalTime startB, LocalTime endB) {
        if (startA == null || endA == null || startB == null || endB == null) {
            return false;
        }
        return startA.isBefore(endB) && startB.isBefore(endA);
    }

    /** Inclusive period sequence ranges, e.g. periods 1-2 and 2-3 overlap. */
    public static boolean sequenceRangesOverlap(int startA, int endA, int startB, int endB) {
        return startA <= endB && startB <= endA;
    }

    public static long durationMinutes(LocalTime start, LocalTime end) {
        if (start == null || end == null) {
            return 0;
        }
        return Duration.between(start, end).toMinutes();
    }
}
