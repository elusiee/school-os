package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.InvigilatorRole;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.AssessmentScheduleConflictDetails;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleRules;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Centralised validation for dated assessment sessions, candidate allocations, invigilators
 * and venues. Shared by every write path and by publication.
 */
@Service
@RequiredArgsConstructor
public class AssessmentValidationService {

    private static final long LONG_SESSION_MINUTES = 360;
    private static final long SHORT_SESSION_MINUTES = 15;

    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentInvigilatorRepository invigilatorRepository;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentSessionClassRepository sessionClassRepository;
    private final AssessmentConfigRepository configRepository;
    private final ClassSectionSubjectRepository classSectionSubjectRepository;
    private final TimetableEntryRepository timetableEntryRepository;
    private final UserRepository userRepository;

    @Transactional
    public ScheduleValidationResponse validate(Assessment assessment, AssessmentVersion version) {
        List<AssessmentSession> sessions = sessionRepository.findDetailedByVersionId(version.getId());
        return validate(assessment, version, sessions);
    }

    @Transactional
    public ScheduleValidationResponse validateDraft(Assessment assessment, AssessmentVersion version) {
        List<AssessmentSession> sessions = sessionRepository.findDetailedByVersionId(version.getId());
        return validate(assessment, version, sessions, false);
    }

    @Transactional
    public ScheduleValidationResponse validate(Assessment assessment, AssessmentVersion version,
                                               List<AssessmentSession> sessions) {
        return validate(assessment, version, sessions, true);
    }

    private ScheduleValidationResponse validate(Assessment assessment, AssessmentVersion version,
                                                List<AssessmentSession> sessions,
                                                boolean publicationReadinessRequired) {
        List<ValidationIssueResponse> errors = new ArrayList<>();
        List<ValidationIssueResponse> warnings = new ArrayList<>();

        if (sessions.isEmpty()) {
            warnings.add(ValidationIssueResponse.of("ASSESSMENT_EMPTY",
                    "This assessment version does not contain any sessions yet."));
        }

        Map<UUID, List<AssessmentCandidate>> candidatesBySession = new HashMap<>();
        for (AssessmentCandidate candidate : candidateRepository.findByVersionId(version.getId())) {
            candidatesBySession.computeIfAbsent(candidate.getSession().getId(), ignored -> new ArrayList<>())
                    .add(candidate);
        }
        Map<UUID, List<AssessmentInvigilator>> invigilatorsBySession = new HashMap<>();
        for (AssessmentInvigilator invigilator : invigilatorRepository.findByVersionId(version.getId())) {
            invigilatorsBySession
                    .computeIfAbsent(invigilator.getSession().getId(), ignored -> new ArrayList<>())
                    .add(invigilator);
        }

        LocalDate from = assessment.getStartDate();
        LocalDate to = assessment.getEndDate();
        List<AssessmentSession> publishedSessions = sessionRepository
                .findPublishedForBranchBetweenExcludingAssessment(
                        assessment.getBranch().getId(), from.minusDays(1), to.plusDays(1),
                        assessment.getId());
        List<AssessmentCandidate> publishedCandidates = candidateRepository
                .findPublishedForBranchBetweenExcludingAssessment(
                        assessment.getBranch().getId(), from.minusDays(1), to.plusDays(1),
                        assessment.getId());
        Map<UUID, AssessmentSession> sessionsById = new HashMap<>();
        publishedSessions.forEach(session -> sessionsById.put(session.getId(), session));
        sessions.forEach(session -> sessionsById.put(session.getId(), session));

        Map<String, List<Slot>> classSlots = new LinkedHashMap<>();
        Map<String, List<Slot>> venueSlots = new LinkedHashMap<>();
        Map<String, List<Slot>> invigilatorSlots = new LinkedHashMap<>();
        Map<String, List<Slot>> studentSlots = new LinkedHashMap<>();

        for (AssessmentSession published : publishedSessions) {
            if (published.getStatus() == AssessmentSessionStatus.CANCELLED) {
                continue;
            }
            addSessionSlots(published, classSlots, venueSlots);
            if (published.getInvigilators() != null) {
                for (AssessmentInvigilator invigilator : published.getInvigilators()) {
                    addSlot(invigilatorSlots, key(invigilator.getUser().getId(), published), published,
                            invigilator.getUser().getId(),
                            userDisplayName(invigilator.getUser()));
                }
            }
        }
        for (AssessmentCandidate candidate : publishedCandidates) {
            AssessmentSession candidateSession = sessionsById.getOrDefault(
                    candidate.getSession().getId(), candidate.getSession());
            addSlot(studentSlots, key(candidate.getStudentProfile().getId(),
                    candidateSession), candidateSession, candidate.getStudentProfile().getId(),
                    "Candidate allocations");
        }

        for (AssessmentSession session : sessions) {
            validateSession(assessment, session, candidatesBySession, invigilatorsBySession,
                    errors, warnings, publicationReadinessRequired);
            if (session.getStatus() == AssessmentSessionStatus.CANCELLED) {
                continue;
            }
            addSessionSlots(session, classSlots, venueSlots);
            List<AssessmentInvigilator> invigilators = invigilatorsBySession
                    .getOrDefault(session.getId(), List.of());
            for (AssessmentInvigilator invigilator : invigilators) {
                addSlot(invigilatorSlots, key(invigilator.getUser().getId(), session), session,
                        invigilator.getUser().getId(),
                        userDisplayName(invigilator.getUser()));
                validateInvigilatorEligibility(assessment, session, invigilator, invigilators, errors);
            }
            for (AssessmentCandidate candidate : candidatesBySession
                    .getOrDefault(session.getId(), List.of())) {
                if (Boolean.TRUE.equals(candidate.getIncluded())) {
                    addSlot(studentSlots, key(candidate.getStudentProfile().getId(), session), session,
                            candidate.getStudentProfile().getId(),
                            "Candidate allocations");
                    validateCandidate(assessment, session, candidate, errors);
                }
            }
        }

        detectOverlaps(classSlots, "CLASS_SESSION_OVERLAP", "CLASS_SECTION",
                "The class section already has another assessment session in this time slot.", errors);
        detectOverlaps(venueSlots, "VENUE_SESSION_OVERLAP", "VENUE",
                "The venue is already hosting another assessment session in this time slot.", errors);
        detectOverlaps(invigilatorSlots, "INVIGILATOR_SESSION_OVERLAP", "INVIGILATOR",
                "The invigilator is already supervising another session in this time slot.", errors);
        detectCandidateOverlaps(studentSlots, errors);

        return new ScheduleValidationResponse(errors.isEmpty(), errors, warnings, OffsetDateTime.now());
    }

    public void assertValid(Assessment assessment, AssessmentVersion version) {
        ScheduleValidationResponse result = validate(assessment, version);
        if (!result.valid()) {
            throw new ScheduleValidationException("The assessment schedule contains conflicts.",
                    result.errors());
        }
    }

    public void assertDraftValid(Assessment assessment, AssessmentVersion version) {
        ScheduleValidationResponse result = validateDraft(assessment, version);
        if (!result.valid()) {
            throw new ScheduleValidationException("The assessment schedule contains conflicts.",
                    result.errors());
        }
    }

    public void assertCandidateCapacity(AssessmentSession session, long includedCount) {
        if (session.getVenue() != null && session.getVenue().getCapacity() != null
                && includedCount > session.getVenue().getCapacity()) {
            throw new ScheduleValidationException("The candidate list exceeds the venue capacity.",
                    List.of(new ValidationIssueResponse("VENUE_CAPACITY_EXCEEDED",
                            "The venue can hold " + session.getVenue().getCapacity()
                                    + " candidates but " + includedCount + " are allocated.",
                            "candidates", session.getId())));
        }
    }

    private void validateSession(Assessment assessment, AssessmentSession session,
                                 Map<UUID, List<AssessmentCandidate>> candidatesBySession,
                                 Map<UUID, List<AssessmentInvigilator>> invigilatorsBySession,
                                 List<ValidationIssueResponse> errors,
                                 List<ValidationIssueResponse> warnings,
                                 boolean publicationReadinessRequired) {
        UUID organizationId = assessment.getOrganization().getId();
        UUID branchId = assessment.getBranch().getId();
        UUID sessionId = session.getId();

        if (session.getAssessmentDate() == null) {
            errors.add(issue("SESSION_DATE_REQUIRED", "A session must have an assessment date.",
                    sessionId, "session.assessmentDate"));
        } else if (session.getAssessmentDate().isBefore(assessment.getStartDate())
                || session.getAssessmentDate().isAfter(assessment.getEndDate())) {
            errors.add(issue("SESSION_OUTSIDE_DATE_RANGE",
                    "The session date must fall inside the assessment's start and end dates.",
                    sessionId, "session.assessmentDate"));
        }

        if (session.getStartTime() == null || session.getEndTime() == null
                || !session.getEndTime().isAfter(session.getStartTime())) {
            errors.add(issue("INVALID_SESSION_TIME",
                    "The session end time must be after its start time.",
                    sessionId, "session.endTime"));
        } else {
            long minutes = Duration.between(session.getStartTime(), session.getEndTime()).toMinutes();
            if (minutes < SHORT_SESSION_MINUTES) {
                warnings.add(issue("SHORT_SESSION",
                        "This session is shorter than " + SHORT_SESSION_MINUTES + " minutes.",
                        sessionId, "session.duration"));
            }
            if (minutes > LONG_SESSION_MINUTES) {
                warnings.add(issue("LONG_SESSION",
                        "This session is longer than " + (LONG_SESSION_MINUTES / 60) + " hours.",
                        sessionId, "session.duration"));
            }
        }

        if (session.getSubject() == null) {
            errors.add(issue("SUBJECT_REQUIRED", "A session must reference a subject.",
                    sessionId, "session.subjectId"));
        } else if (!organizationId.equals(session.getSubject().getOrganization().getId())) {
            errors.add(issue("SUBJECT_OWNERSHIP",
                    "The subject does not belong to this organization.", sessionId,
                    "session.subjectId"));
        } else if (Boolean.FALSE.equals(session.getSubject().getIsActive())) {
            warnings.add(issue("INACTIVE_SUBJECT", "The subject is inactive.", sessionId,
                    "session.subjectId"));
        }

        if (session.getVenue() != null) {
            if (!branchId.equals(session.getVenue().getBranch().getId())
                    || !organizationId.equals(session.getVenue().getOrganization().getId())) {
                errors.add(issue("VENUE_OWNERSHIP", "The venue does not belong to this branch.",
                        sessionId, "session.venueId"));
            }
            if (Boolean.FALSE.equals(session.getVenue().getIsActive())) {
                warnings.add(issue("INACTIVE_VENUE", "The venue is inactive.", sessionId,
                        "session.venueId"));
            }
        }

        Set<AssessmentSessionClass> classes = session.getClassSections() == null
                ? Set.of() : session.getClassSections();
        if (classes.isEmpty()) {
            errors.add(issue("SESSION_CLASSES_REQUIRED",
                    "A session must be linked to at least one class section.", sessionId,
                    "session.classSectionIds"));
        }
        for (AssessmentSessionClass link : classes) {
            if (link.getClassSection() == null) {
                continue;
            }
            if (!branchId.equals(link.getClassSection().getBranch().getId())
                    || !organizationId.equals(link.getClassSection().getOrganization().getId())) {
                errors.add(issue("CLASS_SECTION_OWNERSHIP",
                        "Every class section must belong to this branch.", sessionId,
                        "session.classSectionIds"));
            }
            if (link.getClassSection().getAcademicSession() == null
                    || assessment.getAcademicSession() == null
                    || !link.getClassSection().getAcademicSession().getId()
                        .equals(assessment.getAcademicSession().getId())) {
                errors.add(issue("CLASS_SECTION_ACADEMIC_SESSION",
                        "Every class section must belong to the assessment academic session.",
                        sessionId, "session.classSectionIds"));
            }
            validateComponentMapping(assessment, session, link, errors);
            if (session.getSubject() != null && !classSectionSubjectRepository
                    .existsByClassSectionIdAndSubjectId(link.getClassSection().getId(),
                            session.getSubject().getId())) {
                errors.add(issue("SUBJECT_NOT_ELIGIBLE",
                        "The subject is not assigned to class section "
                                + link.getClassSection().getName() + ".", sessionId,
                        "session.subjectId"));
            }
        }

        List<AssessmentCandidate> candidates = candidatesBySession.getOrDefault(sessionId, List.of());
        long included = candidates.stream()
                .filter(c -> Boolean.TRUE.equals(c.getIncluded())).count();
        if (included == 0 && !classes.isEmpty()) {
            warnings.add(issue("NO_CANDIDATES",
                    "No candidates have been allocated to this session yet.", sessionId,
                    "candidates"));
        }
        if (session.getVenue() != null && session.getVenue().getCapacity() != null
                && included > session.getVenue().getCapacity()) {
            errors.add(issue("VENUE_CAPACITY_EXCEEDED",
                    "The venue can hold " + session.getVenue().getCapacity()
                            + " candidates but " + included + " are allocated.", sessionId,
                    "candidates"));
        }

        List<AssessmentInvigilator> invigilators = invigilatorsBySession
                .getOrDefault(sessionId, List.of());
        if (publicationReadinessRequired && invigilators.isEmpty()) {
            errors.add(issue("NO_INVIGILATOR",
                    "At least one invigilator must be assigned before publication.", sessionId,
                    "invigilators"));
        }
        long chiefs = invigilators.stream()
                .filter(i -> i.getInvigilatorRole() == InvigilatorRole.CHIEF).count();
        if (chiefs > 1) {
            errors.add(issue("MULTIPLE_CHIEF_INVIGILATORS",
                    "Only one chief invigilator may be assigned to a session.", sessionId,
                    "invigilators"));
        }
    }

    private void validateComponentMapping(Assessment assessment, AssessmentSession session,
                                          AssessmentSessionClass mapping,
                                          List<ValidationIssueResponse> errors) {
        AssessmentConfig config = mapping.getAssessmentConfig();
        if (config == null) {
            if (mapping.getDeliveryModeSnapshot() != AssessmentDeliveryMode.PAPER
                    || mapping.getAggregationPolicySnapshot() != AssessmentAggregationPolicy.SINGLE) {
                errors.add(issue("ASSESSMENT_COMPONENT_MAPPING_REQUIRED",
                        "A non-paper session class must map to an assessment component.",
                        session.getId(), "session.componentMappings"));
            }
            return;
        }

        var section = mapping.getClassSection();
        boolean matches = config.getOrganization() != null
                && config.getBranch() != null
                && config.getAcademicSession() != null
                && config.getTerm() != null
                && config.getSubject() != null
                && config.getClasses() != null
                && section.getOrganization() != null
                && section.getBranch() != null
                && section.getAcademicSession() != null
                && section.getClasses() != null
                && assessment.getAcademicSession() != null
                && assessment.getTerm() != null
                && session.getSubject() != null
                && Objects.equals(config.getOrganization().getId(),
                assessment.getOrganization().getId())
                && Objects.equals(config.getBranch().getId(), assessment.getBranch().getId())
                && Objects.equals(config.getAcademicSession().getId(),
                assessment.getAcademicSession().getId())
                && Objects.equals(config.getTerm().getId(), assessment.getTerm().getId())
                && Objects.equals(config.getSubject().getId(), session.getSubject().getId())
                && Objects.equals(config.getClasses().getId(), section.getClasses().getId())
                && Objects.equals(section.getOrganization().getId(),
                assessment.getOrganization().getId())
                && Objects.equals(section.getBranch().getId(), assessment.getBranch().getId())
                && Objects.equals(section.getAcademicSession().getId(),
                assessment.getAcademicSession().getId());
        if (!matches) {
            errors.add(issue("ASSESSMENT_COMPONENT_SCOPE_MISMATCH",
                    "The mapped component must match the assessment's school, branch, academic session, "
                            + "term, subject and class.", session.getId(),
                    "session.componentMappings"));
            return;
        }
        if (!Boolean.TRUE.equals(config.getIsLocked())) {
            errors.add(issue("ASSESSMENT_COMPONENT_UNLOCKED",
                    "Lock the mapped assessment component before publishing this assessment.",
                    session.getId(), "session.componentMappings"));
        }
        if (mapping.getDeliveryModeSnapshot() != config.getDeliveryMode()
                || mapping.getAggregationPolicySnapshot() != config.getAggregationPolicy()) {
            errors.add(issue("ASSESSMENT_COMPONENT_CONFIGURATION_CHANGED",
                    "The component configuration changed after it was mapped. Update the session mapping "
                            + "before publishing.", session.getId(), "session.componentMappings"));
        }
        if (config.getDeliveryMode() == AssessmentDeliveryMode.CBT
                && config.getAggregationPolicy() == AssessmentAggregationPolicy.SINGLE) {
            configRepository.findForUpdateById(config.getId());
            if (sessionClassRepository.countOtherAssessmentsForConfig(
                    config.getId(), assessment.getId()) > 0) {
                errors.add(issue("CBT_COMPONENT_MULTIPLE_ACTIVITIES",
                        "A SINGLE CBT component can be mapped to only one assessment activity.",
                        session.getId(), "session.componentMappings"));
            }
        }
    }

    private void validateInvigilatorEligibility(Assessment assessment, AssessmentSession session,
                                                AssessmentInvigilator invigilator,
                                                List<AssessmentInvigilator> sessionInvigilators,
                                                List<ValidationIssueResponse> errors) {
        User user = invigilator.getUser();
        UUID organizationId = assessment.getOrganization().getId();
        UUID branchId = assessment.getBranch().getId();
        if (user == null) {
            errors.add(issue("INVIGILATOR_REQUIRED", "The invigilator is missing.", session.getId(),
                    "invigilators"));
            return;
        }
        if (!organizationId.equals(user.getOrganization().getId())) {
            errors.add(issue("INVIGILATOR_OWNERSHIP",
                    "The invigilator does not belong to this organization.", session.getId(),
                    "invigilators"));
        }
        if (Boolean.FALSE.equals(user.getIsActive())) {
            errors.add(issue("INACTIVE_INVIGILATOR", "The invigilator account is inactive.",
                    session.getId(), "invigilators"));
        }
        if (!userRepository.existsStaffAssignmentInBranch(user.getId(), organizationId, branchId)) {
            errors.add(issue("INVIGILATOR_BRANCH_ELIGIBILITY",
                    "The selected staff member has no assignment in this branch.",
                    session.getId(), "invigilators"));
        }
        if (session.getAssessmentDate() != null && session.getStartTime() != null
                && session.getEndTime() != null) {
            for (TimetableEntry lesson : timetableEntryRepository.findPublishedByTeacherAndDay(
                    branchId, user.getId(), session.getAssessmentDate().getDayOfWeek())) {
                if (lesson.getStartPeriod() != null && lesson.getEndPeriod() != null
                        && ScheduleRules.timeRangesOverlap(
                        lesson.getStartPeriod().getStartTime(), lesson.getEndPeriod().getEndTime(),
                        session.getStartTime(), session.getEndTime())) {
                    AssessmentScheduleConflictDetails details = new AssessmentScheduleConflictDetails(
                            "TIMETABLE_LESSON", userDisplayName(user), List.of(), null,
                            List.of(new AssessmentScheduleConflictDetails.RelatedSchedule(
                                    lesson.getId(), "TIMETABLE_LESSON", "Published timetable lesson",
                                    lesson.getSubject() == null ? null : lesson.getSubject().getName(),
                                    session.getAssessmentDate(),
                                    lesson.getStartPeriod().getStartTime(),
                                    lesson.getEndPeriod().getEndTime(),
                                    lesson.getClassSection() == null
                                            || lesson.getClassSection().getName() == null
                                            ? List.of() : List.of(lesson.getClassSection().getName()),
                                    lesson.getVenue() == null ? null : lesson.getVenue().getName())));
                    errors.add(new ValidationIssueResponse("INVIGILATOR_TEACHING_CONFLICT",
                            "The invigilator is scheduled to teach a lesson at the same time.",
                            "invigilators", session.getId(), details));
                }
            }
        }
    }

    private void validateCandidate(Assessment assessment, AssessmentSession session,
                                   AssessmentCandidate candidate,
                                   List<ValidationIssueResponse> errors) {
        if (candidate.getStudentProfile() == null) {
            errors.add(issue("CANDIDATE_REQUIRED", "The candidate is missing.", session.getId(),
                    "candidates"));
            return;
        }
        UUID organizationId = assessment.getOrganization().getId();
        UUID branchId = assessment.getBranch().getId();
        if (!organizationId.equals(candidate.getStudentProfile().getOrganization().getId())
                || !branchId.equals(candidate.getStudentProfile().getBranch().getId())) {
            errors.add(issue("CANDIDATE_OWNERSHIP",
                    "The candidate does not belong to this organization and branch.",
                    session.getId(), "candidates"));
        }
        if (candidate.getStudentProfile().getEnrollmentStatus()
                != com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus.ACTIVE
                || Boolean.TRUE.equals(candidate.getStudentProfile().getIsArchived())) {
            errors.add(issue("CANDIDATE_INELIGIBLE",
                    "The candidate is not actively enrolled.", session.getId(), "candidates"));
        }
        if (candidate.getStudentProfile().getCurrentClassSection() == null) {
            errors.add(issue("CANDIDATE_CLASS_MISSING",
                    "The candidate has no current class section.", session.getId(), "candidates"));
        } else {
            var currentSection = candidate.getStudentProfile().getCurrentClassSection();
            if (currentSection.getAcademicSession() == null
                    || assessment.getAcademicSession() == null
                    || !currentSection.getAcademicSession().getId()
                        .equals(assessment.getAcademicSession().getId())) {
                errors.add(issue("CANDIDATE_ACADEMIC_SESSION",
                        "The candidate is not enrolled in the assessment academic session.",
                        session.getId(), "candidates"));
            }
            UUID currentSectionId = currentSection.getId();
            boolean allocatedToSession = session.getClassSections() != null
                    && session.getClassSections().stream()
                        .anyMatch(link -> link.getClassSection() != null
                            && link.getClassSection().getId().equals(currentSectionId));
            if (!allocatedToSession) {
                errors.add(issue("CANDIDATE_SECTION_NOT_IN_SESSION",
                        "The candidate's current class section is not assigned to this session.",
                        session.getId(), "candidates"));
            }
            if (session.getSubject() != null && !classSectionSubjectRepository
                    .existsByClassSectionIdAndSubjectId(currentSectionId,
                            session.getSubject().getId())) {
                errors.add(issue("CANDIDATE_SUBJECT_ELIGIBILITY",
                        "The candidate's class section does not study this subject.",
                        session.getId(), "candidates"));
            }
        }
    }

    private void addSessionSlots(AssessmentSession session, Map<String, List<Slot>> classSlots,
                                 Map<String, List<Slot>> venueSlots) {
        if (session.getAssessmentDate() == null || session.getStartTime() == null
                || session.getEndTime() == null) {
            return;
        }
        if (session.getClassSections() != null) {
            for (AssessmentSessionClass link : session.getClassSections()) {
                if (link.getClassSection() != null) {
                    addSlot(classSlots, key(link.getClassSection().getId(), session), session,
                            link.getClassSection().getId(),
                            link.getClassSection().getName());
                }
            }
        }
        if (session.getVenue() != null) {
            addSlot(venueSlots, key(session.getVenue().getId(), session), session,
                    session.getVenue().getId(), session.getVenue().getName());
        }
    }

    private void addSlot(Map<String, List<Slot>> slots, String key, AssessmentSession session,
                         UUID ownerId, String resourceName) {
        slots.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new Slot(session, ownerId,
                session.getAssessmentDate(), session.getStartTime(), session.getEndTime(),
                resourceName));
    }

    private void detectOverlaps(Map<String, List<Slot>> slots, String code, String resourceType,
                                String message,
                                List<ValidationIssueResponse> errors) {
        for (List<Slot> bucket : slots.values()) {
            for (int i = 0; i < bucket.size(); i++) {
                for (int j = i + 1; j < bucket.size(); j++) {
                    Slot a = bucket.get(i);
                    Slot b = bucket.get(j);
                    if (sameTime(a, b)) {
                        errors.add(overlapIssue(code, resourceType, a, b, message, null));
                    }
                }
            }
        }
    }

    private void detectCandidateOverlaps(Map<String, List<Slot>> slots,
                                         List<ValidationIssueResponse> errors) {
        Map<SessionPair, CandidateOverlap> overlaps = new LinkedHashMap<>();
        for (List<Slot> bucket : slots.values()) {
            for (int i = 0; i < bucket.size(); i++) {
                for (int j = i + 1; j < bucket.size(); j++) {
                    Slot a = bucket.get(i);
                    Slot b = bucket.get(j);
                    if (!sameTime(a, b)) {
                        continue;
                    }
                    SessionPair pair = SessionPair.of(a.session().getId(), b.session().getId());
                    CandidateOverlap overlap = overlaps.computeIfAbsent(pair,
                            ignored -> new CandidateOverlap(a, b));
                    overlap.candidateIds().add(a.ownerId());
                }
            }
        }
        for (CandidateOverlap overlap : overlaps.values()) {
            errors.add(overlapIssue("STUDENT_SESSION_OVERLAP", "CANDIDATE",
                    overlap.first(), overlap.second(),
                    "One or more candidates are allocated to another assessment in this time slot.",
                    overlap.candidateIds().size()));
        }
    }

    private ValidationIssueResponse overlapIssue(String code, String resourceType,
                                                Slot first, Slot second, String message,
                                                Integer overlappingCandidateCount) {
        String resourceName = first.resourceName() != null
                ? first.resourceName() : second.resourceName();
        AssessmentScheduleConflictDetails details = new AssessmentScheduleConflictDetails(
                resourceType, resourceName,
                List.of(sessionSummary(first.session()), sessionSummary(second.session())),
                overlappingCandidateCount);
        UUID sessionId = first.session().getId();
        return new ValidationIssueResponse(code, message, "session." + sessionId, sessionId, details);
    }

    private AssessmentScheduleConflictDetails.Session sessionSummary(AssessmentSession session) {
        Assessment assessment = session.getVersion() == null
                ? null : session.getVersion().getAssessment();
        List<String> classSections = session.getClassSections() == null
                ? List.of()
                : session.getClassSections().stream()
                    .map(AssessmentSessionClass::getClassSection)
                    .filter(Objects::nonNull)
                    .map(section -> section.getName())
                    .filter(Objects::nonNull)
                    .sorted()
                    .toList();
        return new AssessmentScheduleConflictDetails.Session(
                session.getId(),
                assessment == null ? null : assessment.getName(),
                session.getSubject() == null ? null : session.getSubject().getName(),
                session.getAssessmentDate(),
                session.getStartTime(),
                session.getEndTime(),
                classSections,
                session.getVenue() == null ? null : session.getVenue().getName());
    }

    private String userDisplayName(User user) {
        if (user == null) {
            return "Invigilator";
        }
        String name = String.join(" ", Arrays.asList(user.getFirstName(), user.getLastName()).stream()
                .filter(value -> value != null && !value.isBlank())
                .toList()).trim();
        return name.isBlank() ? "Invigilator" : name;
    }

    private boolean sameTime(Slot a, Slot b) {
        return a.date() != null && a.date().equals(b.date())
                && ScheduleRules.timeRangesOverlap(a.start(), a.end(), b.start(), b.end());
    }

    private String key(UUID ownerId, AssessmentSession session) {
        return ownerId + ":" + session.getAssessmentDate();
    }

    private ValidationIssueResponse issue(String code, String message, UUID sessionId, String field) {
        return new ValidationIssueResponse(code, message, field, sessionId);
    }

    private record Slot(AssessmentSession session, UUID ownerId, LocalDate date,
                        LocalTime start, LocalTime end, String resourceName) {
    }

    private record SessionPair(UUID firstId, UUID secondId) {
        private static SessionPair of(UUID first, UUID second) {
            return first.compareTo(second) <= 0
                    ? new SessionPair(first, second) : new SessionPair(second, first);
        }
    }

    private static final class CandidateOverlap {
        private final Slot first;
        private final Slot second;
        private final Set<UUID> candidateIds = new LinkedHashSet<>();

        private CandidateOverlap(Slot first, Slot second) {
            this.first = first;
            this.second = second;
        }

        private Slot first() {
            return first;
        }

        private Slot second() {
            return second;
        }

        private Set<UUID> candidateIds() {
            return candidateIds;
        }
    }
}
