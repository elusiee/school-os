package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicAssessmentEvent;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicAssessmentResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicAssessmentSession;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicScheduleOption;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicTimetableEntry;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicTimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicTimetableResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.SchedulePublicSettings;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.SchedulePublicSettingsRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableVersionRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Signed-out, read-only views. Only PUBLISHED versions are ever loaded, only dedicated public
 * DTOs are returned, and the public visibility flags are re-read on every call so turning a
 * flag off revokes access immediately.
 */
@Service
@RequiredArgsConstructor
public class PublicScheduleService {

    private static final LocalDate MIN_DATE = LocalDate.of(2000, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(2100, 12, 31);

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final SchedulePublicSettingsRepository settingsRepository;
    private final TimetableVersionRepository timetableVersionRepository;
    private final TimetableEntryRepository timetableEntryRepository;
    private final AssessmentSessionRepository assessmentSessionRepository;

    @Transactional(readOnly = true)
    public PublicTimetableResponse timetable(String schoolSlug, UUID requestedBranchId, UUID sessionId, UUID termId) {
        ResolvedScope scope = resolve(schoolSlug, requestedBranchId);
        SchedulePublicSettings settings = scope.settings();
        if (!Boolean.TRUE.equals(settings.getPublicTimetableEnabled())) {
            throw new ResourceNotFoundException("Public timetable access is not enabled for this school.");
        }

        List<TimetableVersion> published = timetableVersionRepository
                .findPublishedByBranch(scope.branch().getId(), null);

        List<PublicScheduleOption> options = published.stream()
                .map(v -> new PublicScheduleOption(
                        v.getTimetable().getAcademicSession().getId(),
                        v.getTimetable().getAcademicSession().getName(),
                        v.getTimetable().getTerm().getId(),
                        v.getTimetable().getTerm().getName()))
                .filter(o -> o.termId() != null)
                .collect(java.util.stream.Collectors.collectingAndThen(
                        java.util.stream.Collectors.toMap(PublicScheduleOption::termId, o -> o, (a, b) -> a, LinkedHashMap::new),
                        m -> new ArrayList<>(m.values())));

        TimetableVersion version = published.stream()
                .filter(v -> termId == null || termId.equals(v.getTimetable().getTerm().getId()))
                .filter(v -> sessionId == null || sessionId.equals(v.getTimetable().getAcademicSession().getId()))
                .sorted(Comparator
                        .comparing((TimetableVersion v) -> v.getTimetable().getTerm().getStartDate() == null ? LocalDate.MIN : v.getTimetable().getTerm().getStartDate(), Comparator.reverseOrder())
                        .thenComparing((TimetableVersion v) -> v.getPublishedAt() == null ? OffsetDateTime.MIN : v.getPublishedAt(), Comparator.reverseOrder()))
                .findFirst()
                .orElse(null);

        if (version == null) {
            return new PublicTimetableResponse(
                    scope.organization().getName(),
                    scope.branch().getName(),
                    sessionId,
                    options.stream().filter(o -> sessionId != null && sessionId.equals(o.sessionId())).map(PublicScheduleOption::sessionName).findFirst().orElse(null),
                    termId,
                    options.stream().filter(o -> termId != null && termId.equals(o.termId())).map(PublicScheduleOption::termName).findFirst().orElse(null),
                    OffsetDateTime.now(),
                    Boolean.TRUE.equals(settings.getPublicTimetableSearchEngineIndexing()),
                    List.of(),
                    List.of(),
                    options);
        }

        boolean showTeachers = Boolean.TRUE.equals(settings.getPublicShowTeacherNames());
        boolean showRooms = Boolean.TRUE.equals(settings.getPublicShowRoomNames());

        List<PublicTimetablePeriod> periods = periodSnapshot(version);
        List<PublicTimetableEntry> entries = timetableEntryRepository
                .findDetailedByVersionId(version.getId())
                .stream()
                .sorted(Comparator.comparing(TimetableEntry::getDayOfWeek)
                        .thenComparing(entry -> entry.getStartPeriod().getSequence()))
                .map(entry -> new PublicTimetableEntry(
                        entry.getClassSection().getName(),
                        entry.getSubject().getName(),
                        entry.getSubject().getCode(),
                        showTeachers ? ScheduleAccessService.displayName(entry.getTeacher()) : null,
                        showRooms && entry.getVenue() != null ? entry.getVenue().getName() : null,
                        entry.getDayOfWeek().name(),
                        entry.getStartPeriod().getName(),
                        entry.getStartPeriod().getStartTime(),
                        entry.getEndPeriod().getEndTime()))
                .toList();

        return new PublicTimetableResponse(
                scope.organization().getName(),
                scope.branch().getName(),
                version.getTimetable().getAcademicSession().getId(),
                version.getTimetable().getAcademicSession().getName(),
                version.getTimetable().getTerm().getId(),
                version.getTimetable().getTerm().getName(),
                OffsetDateTime.now(),
                Boolean.TRUE.equals(settings.getPublicTimetableSearchEngineIndexing()),
                periods,
                entries,
                options);
    }

    @Transactional(readOnly = true)
    public PublicAssessmentResponse assessments(String schoolSlug, UUID requestedBranchId,
                                                UUID sessionId, UUID termId, UUID assessmentId,
                                                LocalDate from, LocalDate to) {
        ResolvedScope scope = resolve(schoolSlug, requestedBranchId);
        SchedulePublicSettings settings = scope.settings();
        if (!Boolean.TRUE.equals(settings.getPublicAssessmentsEnabled())) {
            throw new ResourceNotFoundException(
                    "Public assessment access is not enabled for this school.");
        }

        LocalDate start = from == null ? MIN_DATE : from;
        LocalDate end = to == null ? MAX_DATE : to;
        // Load by term when provided; otherwise load the full branch range and filter below.
        List<AssessmentSession> sessions = termId == null
                ? assessmentSessionRepository.findPublishedByBranchBetween(
                        scope.branch().getId(), start, end)
                : assessmentSessionRepository.findPublishedForPublicView(
                        scope.branch().getId(), termId, start, end);

        // Build options from all published sessions in scope (before narrowing by session/assessment).
        List<PublicScheduleOption> options = sessions.stream()
                .map(s -> s.getVersion().getAssessment())
                .map(a -> new PublicScheduleOption(a.getAcademicSession().getId(), a.getAcademicSession().getName(), a.getTerm().getId(), a.getTerm().getName()))
                .filter(o -> o.termId() != null)
                .collect(java.util.stream.Collectors.collectingAndThen(
                        java.util.stream.Collectors.toMap(PublicScheduleOption::termId, o -> o, (a, b) -> a, LinkedHashMap::new),
                        m -> new ArrayList<>(m.values())));

        // Default to the most recent term when no filter is specified, so the public view
        // doesn't mix terms and "show another term" unexpectedly.
        UUID effectiveTermId = termId;
        UUID effectiveSessionId = sessionId;
        if (effectiveTermId == null && effectiveSessionId == null && assessmentId == null && !options.isEmpty()) {
            PublicScheduleOption latest = sessions.stream()
                    .map(s -> s.getVersion().getAssessment())
                    .sorted(Comparator
                            .comparing((Assessment a) -> a.getTerm().getStartDate() == null ? LocalDate.MIN : a.getTerm().getStartDate(), Comparator.reverseOrder())
                            .thenComparing(Assessment::getStartDate, Comparator.nullsLast(Comparator.reverseOrder())))
                    .map(a -> new PublicScheduleOption(a.getAcademicSession().getId(), a.getAcademicSession().getName(), a.getTerm().getId(), a.getTerm().getName()))
                    .filter(o -> o.termId() != null)
                    .findFirst().orElse(options.get(0));
            effectiveTermId = latest.termId();
            effectiveSessionId = latest.sessionId();
        }

        boolean showInvigilators =
                Boolean.TRUE.equals(settings.getPublicAssessmentsShowInvigilatorNames());
        boolean showVenues = Boolean.TRUE.equals(settings.getPublicAssessmentsShowVenues());

        Map<UUID, Assessment> events = new LinkedHashMap<>();
        Map<UUID, List<PublicAssessmentSession>> sessionsByEvent = new LinkedHashMap<>();
        for (AssessmentSession session : sessions) {
            if (session.getStatus() != null
                    && session.getStatus().name().equals("CANCELLED")) {
                continue;
            }
            Assessment assessment = session.getVersion().getAssessment();
            if (effectiveSessionId != null && !effectiveSessionId.equals(assessment.getAcademicSession().getId())) {
                continue;
            }
            if (effectiveTermId != null && !effectiveTermId.equals(assessment.getTerm().getId())) {
                continue;
            }
            if (assessmentId != null && !assessmentId.equals(assessment.getId())) {
                continue;
            }
            events.putIfAbsent(assessment.getId(), assessment);
            sessionsByEvent.computeIfAbsent(assessment.getId(), ignored -> new ArrayList<>())
                    .add(new PublicAssessmentSession(
                            session.getSubject().getName(),
                            session.getSubject().getCode(),
                            session.getAssessmentDate(),
                            session.getStartTime(),
                            session.getEndTime(),
                            showVenues && session.getVenue() != null
                                    ? session.getVenue().getName() : null,
                            showInvigilators ? invigilatorNames(session) : List.of(),
                            classSectionNames(session)));
        }

        List<PublicAssessmentEvent> assessmentEvents = events.entrySet().stream()
                .map(entry -> {
                    Assessment assessment = entry.getValue();
                    List<PublicAssessmentSession> eventSessions = sessionsByEvent
                            .getOrDefault(entry.getKey(), List.of());
                    eventSessions.sort(Comparator
                            .comparing(PublicAssessmentSession::date)
                            .thenComparing(PublicAssessmentSession::startTime));
                    return new PublicAssessmentEvent(
                            assessment.getName(),
                            assessment.getAssessmentType().name(),
                            assessment.getStartDate(),
                            assessment.getEndDate(),
                            eventSessions);
                })
                .sorted(Comparator.comparing(PublicAssessmentEvent::startDate)
                        .thenComparing(PublicAssessmentEvent::name))
                .toList();

        UUID resolvedSessionId = events.values().stream().findFirst().map(a -> a.getAcademicSession().getId()).orElse(effectiveSessionId);
        String academicSessionName = events.values().stream().findFirst().map(a -> a.getAcademicSession().getName()).orElse(null);
        UUID resolvedTermId = events.values().stream().findFirst().map(a -> a.getTerm().getId()).orElse(effectiveTermId);
        String termName = events.values().stream().findFirst().map(a -> a.getTerm().getName()).orElse(null);

        return new PublicAssessmentResponse(
                scope.organization().getName(),
                scope.branch().getName(),
                resolvedSessionId,
                academicSessionName,
                resolvedTermId,
                termName,
                OffsetDateTime.now(),
                Boolean.TRUE.equals(settings.getPublicAssessmentsSearchEngineIndexing()),
                assessmentEvents,
                options);
    }

    private ResolvedScope resolve(String schoolSlug, UUID requestedBranchId) {
        Organization organization = organizationRepository.findBySlug(schoolSlug)
                .orElseThrow(() -> new ResourceNotFoundException("School workspace not found."));
        Branch branch;
        if (requestedBranchId != null) {
            branch = branchRepository.findByIdAndOrganizationId(requestedBranchId, organization.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Branch not found."));
        } else if (organization.getDefaultBranchId() != null) {
            branch = branchRepository
                    .findByIdAndOrganizationId(organization.getDefaultBranchId(), organization.getId())
                    .orElseGet(() -> defaultBranch(organization));
        } else {
            branch = defaultBranch(organization);
        }
        SchedulePublicSettings settings = settingsRepository
                .findByOrganizationIdAndBranchId(organization.getId(), branch.getId())
                .orElseGet(() -> SchedulePublicSettings.builder()
                        .organization(organization)
                        .branch(branch)
                        .build());
        return new ResolvedScope(organization, branch, settings);
    }

    private Branch defaultBranch(Organization organization) {
        return branchRepository.findFirstByOrganizationIdAndIsDefaultTrue(organization.getId())
                .or(() -> branchRepository.findByOrganizationId(organization.getId()).stream().findFirst())
                .orElseThrow(() -> new ResourceNotFoundException("This school has no branch configured."));
    }

    @SuppressWarnings("unchecked")
    private List<PublicTimetablePeriod> periodSnapshot(TimetableVersion version) {
        List<Map<String, Object>> snapshot = version.getPeriodSnapshot();
        if (snapshot == null) {
            return List.of();
        }
        List<PublicTimetablePeriod> periods = new ArrayList<>();
        for (Map<String, Object> row : snapshot) {
            periods.add(new PublicTimetablePeriod(
                    String.valueOf(row.get("name")),
                    row.get("sequence") instanceof Number number ? number.intValue() : null,
                    parseTime(row.get("startTime")),
                    parseTime(row.get("endTime")),
                    Boolean.TRUE.equals(row.get("isBreak"))));
        }
        periods.sort(Comparator.comparing(PublicTimetablePeriod::sequence,
                Comparator.nullsLast(Integer::compareTo)));
        return periods;
    }

    private LocalTime parseTime(Object value) {
        return value == null ? null : LocalTime.parse(value.toString());
    }

    private List<String> invigilatorNames(AssessmentSession session) {
        if (session.getInvigilators() == null) {
            return List.of();
        }
        return session.getInvigilators().stream()
                .map(AssessmentInvigilator::getUser)
                .filter(user -> user != null)
                .map(ScheduleAccessService::displayName)
                .toList();
    }

    private List<String> classSectionNames(AssessmentSession session) {
        if (session.getClassSections() == null) {
            return List.of();
        }
        Set<String> names = new LinkedHashSet<>();
        session.getClassSections().forEach(link -> {
            if (link.getClassSection() != null) {
                names.add(link.getClassSection().getName());
            }
        });
        return List.copyOf(names);
    }

    private record ResolvedScope(Organization organization, Branch branch,
                                 SchedulePublicSettings settings) {
    }
}
