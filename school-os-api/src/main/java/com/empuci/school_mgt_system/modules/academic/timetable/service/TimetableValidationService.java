package com.empuci.school_mgt_system.modules.academic.timetable.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleRules;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.Timetable;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetablePeriodRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Centralised validation for the regular weekly timetable. It is used by manual entry
 * creation, edits, bulk scheduling, explicit validation and publication so every write path
 * enforces the same class/teacher/room/period rules.
 */
@Service
@RequiredArgsConstructor
public class TimetableValidationService {

    private final TimetablePeriodRepository periodRepository;
    private final ClassSectionSubjectRepository classSectionSubjectRepository;
    private final UserRepository userRepository;

    public ScheduleValidationResponse validate(Timetable timetable, TimetableVersion version,
                                               List<TimetableEntry> entries) {
        List<ValidationIssueResponse> errors = new ArrayList<>();
        List<ValidationIssueResponse> warnings = new ArrayList<>();

        if (entries.isEmpty()) {
            errors.add(ValidationIssueResponse.of("TIMETABLE_EMPTY",
                    "The timetable version does not contain any lessons."));
        }

        List<TimetablePeriod> periods = periodRepository
                .findByBranchIdOrderBySequenceAsc(timetable.getBranch().getId());
        Map<Integer, TimetablePeriod> periodsBySequence = new HashMap<>();
        for (TimetablePeriod period : periods) {
            periodsBySequence.put(period.getSequence(), period);
        }

        Map<String, List<OccupiedSlot>> sectionSlots = new LinkedHashMap<>();
        Map<String, List<OccupiedSlot>> teacherSlots = new LinkedHashMap<>();
        Map<String, List<OccupiedSlot>> venueSlots = new LinkedHashMap<>();
        Map<UUID, TimetableEntry> groupRepresentative = new HashMap<>();
        Map<UUID, List<TimetableEntry>> groups = new LinkedHashMap<>();

        for (TimetableEntry entry : entries) {
            validateReference(timetable, entry, periodsBySequence, errors, warnings);
            addSlot(sectionSlots, slotKey(entry, "section"), entry);
            addSlot(teacherSlots, slotKey(entry, "teacher"), entry);
            if (entry.getVenue() != null) {
                addSlot(venueSlots, slotKey(entry, "venue"), entry);
            }

            if (entry.getGroupId() != null) {
                groups.computeIfAbsent(entry.getGroupId(), ignored -> new ArrayList<>()).add(entry);
                TimetableEntry first = groupRepresentative.putIfAbsent(entry.getGroupId(), entry);
                if (first != null && !sameGroupShape(first, entry)) {
                    errors.add(issue("INCONSISTENT_LESSON_GROUP",
                            "A multi-period lesson group must keep the same class section, subject, "
                                    + "teacher, venue and day for every period.",
                            entry));
                }
            }
        }

        validateGroups(groups, errors);

        detectOverlaps(sectionSlots, "CLASS_SLOT_CONFLICT",
                "The class section already has a lesson in one of these periods.", errors);
        detectOverlaps(teacherSlots, "TEACHER_SLOT_CONFLICT",
                "The teacher is already teaching another class in one of these periods.", errors);
        detectOverlaps(venueSlots, "VENUE_SLOT_CONFLICT",
                "The room is already occupied in one of these periods.", errors);

        return new ScheduleValidationResponse(errors.isEmpty(), errors, warnings, OffsetDateTime.now());
    }

    public void assertValid(Timetable timetable, TimetableVersion version, List<TimetableEntry> entries) {
        ScheduleValidationResponse result = validate(timetable, version, entries);
        if (!result.valid()) {
            throw new ScheduleValidationException("The timetable contains scheduling conflicts.",
                    result.errors());
        }
    }

    private void validateReference(Timetable timetable, TimetableEntry entry,
                                   Map<Integer, TimetablePeriod> periodsBySequence,
                                   List<ValidationIssueResponse> errors,
                                   List<ValidationIssueResponse> warnings) {
        UUID organizationId = timetable.getOrganization().getId();
        UUID branchId = timetable.getBranch().getId();

        if (entry.getClassSection() == null) {
            errors.add(issue("CLASS_SECTION_REQUIRED", "A lesson must reference a class section.", entry));
        } else {
            if (!branchId.equals(entry.getClassSection().getBranch().getId())
                    || !organizationId.equals(entry.getClassSection().getOrganization().getId())) {
                errors.add(issue("BRANCH_OWNERSHIP", "The class section does not belong to this branch.",
                        entry));
            }
            if (entry.getClassSection().getAcademicSession() != null
                    && !timetable.getAcademicSession().getId()
                    .equals(entry.getClassSection().getAcademicSession().getId())) {
                errors.add(issue("ACADEMIC_SESSION_MISMATCH",
                        "The class section belongs to a different academic session.", entry));
            }
            if (Boolean.FALSE.equals(entry.getClassSection().getIsActive())) {
                warnings.add(issue("INACTIVE_CLASS_SECTION",
                        "The class section is inactive.", entry));
            }
        }

        if (entry.getSubject() == null) {
            errors.add(issue("SUBJECT_REQUIRED", "A lesson must reference a subject.", entry));
        } else if (!organizationId.equals(entry.getSubject().getOrganization().getId())) {
            errors.add(issue("SUBJECT_OWNERSHIP", "The subject does not belong to this organization.",
                    entry));
        } else if (Boolean.FALSE.equals(entry.getSubject().getIsActive())) {
            warnings.add(issue("INACTIVE_SUBJECT", "The subject is inactive.", entry));
        }

        if (entry.getTeacher() == null) {
            errors.add(issue("TEACHER_REQUIRED", "A lesson must reference a teacher.", entry));
        } else {
            if (!organizationId.equals(entry.getTeacher().getOrganization().getId())) {
                errors.add(issue("TEACHER_OWNERSHIP", "The teacher does not belong to this organization.",
                        entry));
            }
            if (Boolean.FALSE.equals(entry.getTeacher().getIsActive())) {
                errors.add(issue("INACTIVE_TEACHER", "The teacher account is inactive.", entry));
            }
            if (!userRepository.existsStaffAssignmentInBranch(
                    entry.getTeacher().getId(), organizationId, branchId)) {
                errors.add(issue("TEACHER_BRANCH_ELIGIBILITY",
                        "The teacher has no staff assignment in this branch.", entry));
            }
        }

        if (entry.getClassSection() != null && entry.getSubject() != null
                && entry.getTeacher() != null) {
            ClassSectionSubject assignment = classSectionSubjectRepository
                    .findByClassSectionIdAndSubjectId(
                            entry.getClassSection().getId(), entry.getSubject().getId())
                    .orElse(null);
            if (assignment == null) {
                errors.add(issue("SUBJECT_NOT_ELIGIBLE",
                        "The subject is not assigned to the selected class section.", entry));
            } else if (assignment.getTeacher() != null
                    && !assignment.getTeacher().getId().equals(entry.getTeacher().getId())) {
                errors.add(issue("TEACHER_NOT_ELIGIBLE",
                        "The selected teacher is not the assigned teacher for this subject.", entry));
            }
        }

        if (entry.getVenue() != null) {
            if (!branchId.equals(entry.getVenue().getBranch().getId())
                    || !organizationId.equals(entry.getVenue().getOrganization().getId())) {
                errors.add(issue("VENUE_OWNERSHIP", "The room does not belong to this branch.", entry));
            }
            if (Boolean.FALSE.equals(entry.getVenue().getIsActive())) {
                warnings.add(issue("INACTIVE_VENUE", "The room is inactive.", entry));
            }
        }

        TimetablePeriod start = entry.getStartPeriod();
        TimetablePeriod end = entry.getEndPeriod();
        if (start == null || end == null) {
            errors.add(issue("PERIOD_REQUIRED", "A lesson must reference a start and end period.", entry));
            return;
        }
        if (!branchId.equals(start.getBranch().getId()) || !branchId.equals(end.getBranch().getId())) {
            errors.add(issue("PERIOD_OWNERSHIP", "The period does not belong to this branch.", entry));
        }
        if (start.getSequence() > end.getSequence()) {
            errors.add(issue("INVALID_PERIOD_RANGE",
                    "The end period must not come before the start period.", entry));
            return;
        }
        for (int sequence = start.getSequence(); sequence <= end.getSequence(); sequence++) {
            TimetablePeriod period = periodsBySequence.get(sequence);
            if (period == null) {
                errors.add(issue("MISSING_PERIOD",
                        "No school period is configured for sequence " + sequence + ".", entry));
            } else if (Boolean.TRUE.equals(period.getIsBreak())) {
                errors.add(issue("PERIOD_BREAK_OVERLAP",
                        "A lesson cannot span a break period.", entry));
            }
        }
        if (!Boolean.TRUE.equals(start.getIsActive()) || !Boolean.TRUE.equals(end.getIsActive())) {
            warnings.add(issue("INACTIVE_PERIOD", "The lesson uses an inactive period.", entry));
        }
    }

    private void validateGroups(Map<UUID, List<TimetableEntry>> groups,
                                List<ValidationIssueResponse> errors) {
        for (List<TimetableEntry> group : groups.values()) {
            if (group.size() < 2) {
                continue;
            }
            List<TimetableEntry> ordered = new ArrayList<>(group);
            ordered.sort((a, b) -> Integer.compare(
                    a.getStartPeriod().getSequence(), b.getStartPeriod().getSequence()));
            int expectedSequence = ordered.get(0).getStartPeriod().getSequence();
            for (TimetableEntry entry : ordered) {
                if (entry.getStartPeriod().getSequence() != expectedSequence
                        || entry.getEndPeriod().getSequence() < entry.getStartPeriod().getSequence()) {
                    errors.add(issue("NON_CONSECUTIVE_LESSON_GROUP",
                            "A multi-period lesson group must cover consecutive periods without gaps "
                                    + "or overlaps.",
                            entry));
                    break;
                }
                expectedSequence = entry.getEndPeriod().getSequence() + 1;
            }
        }
    }

    private boolean sameGroupShape(TimetableEntry first, TimetableEntry other) {        return first.getClassSection().getId().equals(other.getClassSection().getId())
                && first.getSubject().getId().equals(other.getSubject().getId())
                && first.getTeacher().getId().equals(other.getTeacher().getId())
                && sameVenue(first, other)
                && first.getDayOfWeek() == other.getDayOfWeek();
    }

    private boolean sameVenue(TimetableEntry a, TimetableEntry b) {
        UUID left = a.getVenue() == null ? null : a.getVenue().getId();
        UUID right = b.getVenue() == null ? null : b.getVenue().getId();
        return left == null ? right == null : left.equals(right);
    }

    private void addSlot(Map<String, List<OccupiedSlot>> slots, String key, TimetableEntry entry) {
        slots.computeIfAbsent(key, ignored -> new ArrayList<>())
                .add(new OccupiedSlot(entry.getId(), entry.getStartPeriod().getSequence(),
                        entry.getEndPeriod().getSequence()));
    }

    private void detectOverlaps(Map<String, List<OccupiedSlot>> slots, String code,
                                String message, List<ValidationIssueResponse> errors) {
        for (List<OccupiedSlot> bucket : slots.values()) {
            for (int i = 0; i < bucket.size(); i++) {
                for (int j = i + 1; j < bucket.size(); j++) {
                    OccupiedSlot a = bucket.get(i);
                    OccupiedSlot b = bucket.get(j);
                    if (ScheduleRules.sequenceRangesOverlap(a.start(), a.end(), b.start(), b.end())) {
                        errors.add(new ValidationIssueResponse(code, message,
                                "entry." + a.entryId(), a.entryId()));
                    }
                }
            }
        }
    }

    private String slotKey(TimetableEntry entry, String kind) {
        UUID owner = switch (kind) {
            case "section" -> entry.getClassSection().getId();
            case "teacher" -> entry.getTeacher().getId();
            default -> entry.getVenue() == null ? null : entry.getVenue().getId();
        };
        return entry.getDayOfWeek() + ":" + owner;
    }

    private ValidationIssueResponse issue(String code, String message, TimetableEntry entry) {
        UUID id = entry.getId();
        return new ValidationIssueResponse(code, message, id == null ? "entry" : "entry." + id, id);
    }

    private record OccupiedSlot(UUID entryId, int start, int end) {
    }
}
