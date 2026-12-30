package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateMovementRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateSettingsUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateActivityPage;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateActivityResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateCampusEntryResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateDashboardStatsResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateEventResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateReportPage;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateReconciliationItem;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateSettingsResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupReleaseReportRow;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.entity.GateEvent;
import com.empuci.school_mgt_system.modules.gate.enums.GateClassification;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseStatus;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateLocationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupReleaseRecordRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GateService {

    private static final Instant EARLIEST_CAMPUS_EVENT = Instant.parse("0001-01-01T00:00:00Z");
    private static final Instant AFTER_LATEST_CAMPUS_EVENT = Instant.parse("9999-12-31T23:59:59.999999Z");

    private final GateEventRepository gateEventRepository;
    private final GateConfigurationRepository gateConfigurationRepository;
    private final GateLocationRepository gateLocationRepository;
    private final PickupReleaseRecordRepository pickupReleaseRecordRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final BranchRepository branchRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final AssetService assetService;
    private final GatePolicyEvaluator gatePolicyEvaluator;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public GateEventResponse recordArrival(GateMovementRequest request, UUID actingUserId) {
        return recordMovement(request, actingUserId, GateEventType.ARRIVAL);
    }

    @Transactional
    public GateEventResponse recordDeparture(GateMovementRequest request, UUID actingUserId) {
        return recordMovement(request, actingUserId, GateEventType.DEPARTURE);
    }

    private GateEventResponse recordMovement(GateMovementRequest request, UUID actingUserId, GateEventType eventType) {
        if (request == null || request.studentProfileId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student profile ID is required");
        }
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Branch context is required");
        }
        Branch branch = requireBranchInOrganization(branchId);
        if (eventType == GateEventType.DEPARTURE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Use the student dismissal confirmation or verified pickup release workflow");
        }

        StudentProfile student = studentProfileRepository
                .findForGateMovement(
                        request.studentProfileId(), branchId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        if (Boolean.TRUE.equals(student.getIsArchived())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        GateEvent latestEvent = gateEventRepository
                .findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                        organizationId, branchId, student.getId())
                .orElse(null);
        boolean currentlyInside = latestEvent != null
                && latestEvent.getEventType() == GateEventType.ARRIVAL;
        if (eventType == GateEventType.ARRIVAL && currentlyInside) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student is already recorded on campus");
        }
        if (eventType == GateEventType.DEPARTURE && !currentlyInside) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student is not recorded on campus");
        }

        Instant eventTime = Instant.now();
        LocalTime localEventTime = eventTime.atZone(zoneFor(branch)).toLocalTime();
        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(branchId, organizationId)
                .orElse(null);
        if (configuration != null && !Boolean.TRUE.equals(configuration.getActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Gate is inactive");
        }
        String classification = eventType == GateEventType.ARRIVAL
                ? classifyArrival(configuration, localEventTime)
                : classifyDeparture(configuration, localEventTime);

        GateEvent event = GateEvent.builder()
                .organization(organization(organizationId))
                .branch(branch)
                .studentProfile(student)
                .eventType(eventType)
                .eventTime(eventTime)
                .recordedAt(eventTime)
                .gateLocation(request.gateLocationId() == null
                        ? null
                        : gateLocationRepository.findByIdAndBranchIdAndOrganizationId(
                                request.gateLocationId(), branchId, organizationId)
                                .orElseThrow(() -> new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "Gate location not found")))
                .recordedByUser(userIdOrNull(actingUserId))
                .method(toMethod(request.method()))
                .classification(toClassification(classification))
                .notes(sanitizeNotes(request.notes()))
                .build();

        GateEvent saved = gateEventRepository.save(event);
        User actor = userIdOrNull(actingUserId);
        if (actor != null) {
            auditService.record(actor, branchId, "GATE_" + eventType.name(), "GATE_EVENT", saved.getId(),
                    "outcome=SUCCESS; eventType=" + eventType.name());
        }
        eventPublisher.publishEvent(new GateNotificationEvent(organizationId, branchId, student.getId(),
                (student.getFirstName() + " " + student.getLastName()).trim(), eventType.name(), eventTime));

        return toEventResponse(saved, student);
    }

    private GateEventResponse toEventResponse(GateEvent event, StudentProfile student) {
        return new GateEventResponse(
                event.getId(),
                student.getId(),
                student.getFirstName(),
                student.getLastName(),
                student.getAdmissionNumber(),
                event.getEventType() == null ? null : event.getEventType().name(),
                event.getEventTime(),
                event.getRecordedAt(),
                event.getGateLocation() == null ? null : event.getGateLocation().getId(),
                event.getRecordedByUser() == null ? null : event.getRecordedByUser().getId(),
                event.getMethod() == null ? null : event.getMethod().name(),
                event.getClassification() == null ? null : event.getClassification().name());
    }

    private String classifyArrival(GateConfiguration configuration, LocalTime eventTime) {
        if (configuration == null || configuration.getExpectedArrivalTime() == null) {
            return "ON_TIME";
        }
        int graceMinutes = configuration.getGracePeriodMinutes() == null ? 0 : configuration.getGracePeriodMinutes().intValue();
        LocalTime lateFrom = configuration.getExpectedArrivalTime().plusMinutes(graceMinutes);
        return eventTime.isAfter(lateFrom) ? "LATE" : "ON_TIME";
    }

    private String classifyDeparture(GateConfiguration configuration, LocalTime eventTime) {
        if (configuration == null || configuration.getDismissalTime() == null) {
            return null;
        }
        int earlyDepartureMinutes = configuration.getEarlyDepartureMinutes() == null
                ? 0
                : configuration.getEarlyDepartureMinutes().intValue();
        LocalTime earlyCutoff = configuration.getDismissalTime().minusMinutes(earlyDepartureMinutes);
        return eventTime.isBefore(earlyCutoff) ? "EARLY_DEPARTURE" : null;
    }

    private GateEventMethod toMethod(String method) {
        if (method == null || method.isBlank()) {
            return GateEventMethod.MANUAL;
        }
        try {
            return GateEventMethod.valueOf(method.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported gate movement method");
        }
    }

    private String sanitizeNotes(String notes) {
        if (notes == null) return null;
        String cleaned = notes.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").trim();
        return cleaned.length() > 2000 ? cleaned.substring(0, 2000) : cleaned;
    }

    private GateClassification toClassification(String classification) {
        if (classification == null) {
            return null;
        }
        try {
            return GateClassification.valueOf(classification);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private User userIdOrNull(UUID userId) {
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId).orElse(null);
    }

    private Organization organization(UUID organizationId) {
        return organizationRepository.findById(organizationId).orElse(null);
    }

    @Transactional(readOnly = true)
    public List<GateCampusEntryResponse> campus(UUID branchId) {
        return campus(branchId, 0, 100);
    }

    @Transactional(readOnly = true)
    public List<GateCampusEntryResponse> campus(UUID branchId, int page, int size) {
        return campus(branchId, page, size, null, null, null);
    }

    @Transactional(readOnly = true)
    public List<GateCampusEntryResponse> campus(
            UUID branchId, int page, int size, String search, UUID classSectionId, LocalDate arrivalDate) {
        Branch branch = requireBranchInOrganization(branchId);
        String searchTerm = search == null || search.isBlank()
                ? null : "%" + search.trim().toLowerCase(java.util.Locale.ROOT) + "%";
        if (searchTerm != null && searchTerm.length() > 102) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search must be 100 characters or fewer");
        }
        Instant arrivalFrom = arrivalDate == null
                ? EARLIEST_CAMPUS_EVENT : arrivalDate.atStartOfDay(zoneFor(branch)).toInstant();
        Instant arrivalTo = arrivalDate == null
                ? AFTER_LATEST_CAMPUS_EVENT : arrivalDate.plusDays(1).atStartOfDay(zoneFor(branch)).toInstant();
        Page<GateEvent> latestEvents = gateEventRepository.findCurrentCampusPage(
                TenantContext.getOrganizationId(), branchId, searchTerm, classSectionId, arrivalFrom, arrivalTo,
                safePageRequest(page, size));
        boolean pickupRequired = pickupVerificationRequired(branchId, TenantContext.getOrganizationId());
        Instant evaluatedAt = Instant.now();
        List<GateCampusEntryResponse> result = new ArrayList<>();
        for (GateEvent event : latestEvents.getContent()) {
            StudentProfile student = event.getStudentProfile();
            GatePolicyEvaluator.Evaluation policy = gatePolicyEvaluator.evaluateForDisplay(student, evaluatedAt);
            result.add(new GateCampusEntryResponse(
                    student.getId(),
                    student.getFirstName(),
                    student.getLastName(),
                    student.getAdmissionNumber(),
                    event.getEventType().name(),
                    event.getEventTime(),
                    event.getClassification() == null ? null : event.getClassification().name(),
                    "INSIDE", "/gate/campus/" + student.getId() + "/photo",
                    student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName(),
                    pickupRequired,
                    policy.pickupRequired(),
                    policy.restrictionMatched() || policy.failClosed(),
                    !policy.failClosed(),
                    policy.explanation()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public AssetService.AssetContent campusPhoto(UUID studentId) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        requireBranchInOrganization(branchId);
        StudentProfile student = studentProfileRepository
                .findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        GateEvent latestEvent = gateEventRepository
                .findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                        organizationId, branchId, studentId)
                .filter(event -> event.getEventType() == GateEventType.ARRIVAL)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student is not currently on campus"));
        if (student.getProfilePhotoAssetId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student photo not found");
        }
        return assetService.studentPhotoContent(student.getProfilePhotoAssetId(), organizationId, branchId);
    }

    @Transactional(readOnly = true)
    public GateDashboardStatsResponse dashboard(UUID branchId, LocalDate date) {
        Branch branch = requireBranchInOrganization(branchId);
        ZoneId zone = zoneFor(branch);
        LocalDate schoolDay = date == null ? LocalDate.now(zone) : date;
        Instant windowStart = schoolDay.atStartOfDay(zone).toInstant();
        Instant windowEnd = Instant.now();
        UUID organizationId = TenantContext.getOrganizationId();
        long eligibleStudents = studentProfileRepository
                .countByOrganizationIdAndBranchIdAndIsArchivedFalse(organizationId, branchId);
        long arrived = gateEventRepository.countDistinctStudentsInWindow(
                organizationId, branchId, GateEventType.ARRIVAL, windowStart, windowEnd);
        long lateArrivals = gateEventRepository.countClassificationInWindow(
                organizationId, branchId, GateEventType.ARRIVAL, GateClassification.LATE, windowStart, windowEnd);
        Page<GateEvent> onCampusPage = gateEventRepository.findCurrentCampusPage(
                organizationId, branchId, null, null, EARLIEST_CAMPUS_EVENT, AFTER_LATEST_CAMPUS_EVENT,
                PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "eventTime")));
        boolean pickupRequired = pickupVerificationRequired(branchId, organizationId);
        List<GateCampusEntryResponse> onCampus =
                campusEntries(onCampusPage.getContent(), pickupRequired, Instant.now());
        long departed = gateEventRepository.countDistinctStudentsByTypesInWindow(
                organizationId, branchId, List.of(GateEventType.DEPARTURE, GateEventType.EXCEPTIONAL_RELEASE),
                windowStart, windowEnd);
        long earlyDepartures = gateEventRepository.countClassificationInWindow(
                organizationId, branchId, GateEventType.DEPARTURE, GateClassification.EARLY_DEPARTURE,
                windowStart, windowEnd);
        Instant nextDay = schoolDay.plusDays(1).atStartOfDay(zone).toInstant();
        Instant pickupEnd = nextDay.isBefore(windowEnd) ? nextDay : windowEnd;
        long pickupActivity = pickupReleaseRecordRepository
                .countByBranchIdAndStatusAndReleaseTimeGreaterThanEqualAndReleaseTimeLessThan(
                        branchId, PickupReleaseStatus.COMPLETED, windowStart, pickupEnd);
        long exceptionalReleases = gateEventRepository.countExceptionalReleasesInWindow(
                organizationId, branchId, windowStart, windowEnd);

        return new GateDashboardStatsResponse(
                eligibleStudents,
                arrived,
                Math.max(0, eligibleStudents - arrived),
                lateArrivals,
                onCampusPage.getTotalElements(),
                departed,
                earlyDepartures,
                pickupActivity,
                exceptionalReleases,
                onCampus);
    }

    @Transactional(readOnly = true)
    public GateActivityPage activity(
            UUID branchId, Instant from, Instant to, int page, int size,
            GateEventType eventType, GateEventMethod method, UUID studentId,
            GateClassification classification, UUID classSectionId, String search) {
        Branch branch = requireBranchInOrganization(branchId);
        Instant windowFrom = from == null ? Instant.now().minusSeconds(86400) : from;
        Instant windowTo = to == null ? Instant.now() : to;
        if (windowFrom.isAfter(windowTo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Activity start must not be after end");
        }
        String searchTerm = search == null || search.isBlank()
                ? null : "%" + search.trim().toLowerCase(java.util.Locale.ROOT) + "%";
        if (searchTerm != null && searchTerm.length() > 102) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search must be 100 characters or fewer");
        }
        Page<GateEvent> events = gateEventRepository.searchActivity(
                TenantContext.getOrganizationId(), branchId, windowFrom, windowTo, eventType, method, studentId,
                classification, classSectionId, searchTerm,
                safePageRequest(page, size));
        List<GateActivityResponse> content = events.getContent().stream().map(this::toActivityResponse).toList();
        return new GateActivityPage(content, new GateActivityPage.PageInfo(
                events.getSize(), events.getNumber(), events.getTotalElements(), events.getTotalPages()));
    }

    private GateActivityResponse toActivityResponse(GateEvent event) {
        StudentProfile student = event.getStudentProfile();
        return new GateActivityResponse(
                event.getId(),
                student == null ? null : student.getId(),
                student == null ? null : student.getFirstName(),
                student == null ? null : student.getLastName(),
                student == null ? null : student.getAdmissionNumber(),
                event.getEventType() == null ? null : event.getEventType().name(),
                event.getEventTime(),
                event.getRecordedAt(),
                event.getGateLocation() == null ? null : event.getGateLocation().getId(),
                event.getRecordedByUser() == null ? null : event.getRecordedByUser().getId(),
                event.getMethod() == null ? null : event.getMethod().name(),
                event.getClassification() == null ? null : event.getClassification().name(),
                student == null || student.getCurrentClassSection() == null
                        ? null : student.getCurrentClassSection().getName());
    }

    @Transactional(readOnly = true)
    public List<GateEventResponse> lateArrivals(UUID branchId, LocalDate date) {
        Branch branch = requireBranchInOrganization(branchId);
        ZoneId zone = zoneFor(branch);
        Instant windowStart = date == null
                ? LocalDate.now(zone).atStartOfDay(zone).toInstant()
                : date.atStartOfDay(zone).toInstant();
        Instant windowEnd = Instant.now();
        List<GateEvent> events = gateEventRepository.findLateArrivals(
                TenantContext.getOrganizationId(), branchId, windowStart, windowEnd);
        List<GateEventResponse> result = new ArrayList<>();
        for (GateEvent event : events) {
            StudentProfile student = event.getStudentProfile();
            result.add(new GateEventResponse(
                    event.getId(),
                    student == null ? null : student.getId(),
                    student == null ? null : student.getFirstName(),
                    student == null ? null : student.getLastName(),
                    student == null ? null : student.getAdmissionNumber(),
                    event.getEventType() == null ? null : event.getEventType().name(),
                    event.getEventTime(),
                    event.getRecordedAt(),
                    event.getGateLocation() == null ? null : event.getGateLocation().getId(),
                    event.getRecordedByUser() == null ? null : event.getRecordedByUser().getId(),
                    event.getMethod() == null ? null : event.getMethod().name(),
                    event.getClassification() == null ? null : event.getClassification().name()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public GateReportPage<PickupReleaseReportRow> pickupReport(
            UUID branchId, LocalDate fromDate, LocalDate toDate, int page, int size,
            String status, UUID classSectionId, String search) {
        Branch branch = requireBranchInOrganization(branchId);
        ZoneId zone = zoneFor(branch);
        LocalDate from = fromDate == null ? LocalDate.now(zone) : fromDate;
        LocalDate to = toDate == null ? from : toDate;
        if (to.isBefore(from) || to.isAfter(from.plusDays(365))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Report date range must be ordered and no longer than 366 days");
        }
        String searchTerm = normalizedSearch(search);
        PickupReleaseStatus releaseStatus = null;
        if (status != null && !status.isBlank()) {
            try {
                releaseStatus = PickupReleaseStatus.valueOf(status.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported pickup report status");
            }
        }
        Page<PickupReleaseReportRow> releases = pickupReleaseRecordRepository.searchReport(
                TenantContext.getOrganizationId(), branchId,
                from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant(),
                releaseStatus, classSectionId, searchTerm, safePageRequest(page, size, Sort.unsorted()));
        return new GateReportPage<>(releases.getContent(), new GateReportPage.PageInfo(
                releases.getSize(), releases.getNumber(), releases.getTotalElements(), releases.getTotalPages()));
    }

    @Transactional(readOnly = true)
    public GateReportPage<GateReconciliationItem> reconciliation(
            UUID branchId, LocalDate date, int page, int size, String search, UUID classSectionId) {
        Branch branch = requireBranchInOrganization(branchId);
        ZoneId zone = zoneFor(branch);
        LocalDate schoolDay = date == null ? LocalDate.now(zone) : date;
        Page<GateReconciliationItem> items = gateEventRepository.findOpenArrivalsBeforeDay(
                TenantContext.getOrganizationId(), branchId, schoolDay.atStartOfDay(zone).toInstant(),
                normalizedSearch(search), classSectionId, safePageRequest(page, size));
        return new GateReportPage<>(items.getContent(), new GateReportPage.PageInfo(
                items.getSize(), items.getNumber(), items.getTotalElements(), items.getTotalPages()));
    }

    private String normalizedSearch(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String trimmed = search.trim();
        if (trimmed.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search must be 100 characters or fewer");
        }
        return "%" + trimmed.toLowerCase(java.util.Locale.ROOT) + "%";
    }

    private List<GateCampusEntryResponse> campusEntries(
            List<GateEvent> latestEvents, boolean pickupRequired, Instant evaluatedAt) {
        return latestEvents.stream().map(event -> {
            StudentProfile student = event.getStudentProfile();
            GatePolicyEvaluator.Evaluation policy = gatePolicyEvaluator.evaluateForDisplay(student, evaluatedAt);
            return new GateCampusEntryResponse(student.getId(), student.getFirstName(), student.getLastName(),
                    student.getAdmissionNumber(), event.getEventType().name(), event.getEventTime(),
                    event.getClassification() == null ? null : event.getClassification().name(), "INSIDE",
                    "/gate/campus/" + student.getId() + "/photo",
                    student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName(),
                    pickupRequired, policy.pickupRequired(),
                    policy.restrictionMatched() || policy.failClosed(),
                    !policy.failClosed(), policy.explanation());
        }).toList();
    }

    private boolean pickupVerificationRequired(UUID branchId, UUID organizationId) {
        return gateConfigurationRepository.findByBranchIdAndOrganizationId(branchId, organizationId)
                .map(configuration -> !Boolean.FALSE.equals(configuration.getPickupVerificationRequired()))
                .orElse(true);
    }

    private PageRequest safePageRequest(int page, int size) {
        return safePageRequest(page, size, Sort.by(Sort.Direction.DESC, "eventTime"));
    }

    private PageRequest safePageRequest(int page, int size, Sort sort) {
        if (page < 0 || size < 1 || size > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be non-negative and size must be 1 to 200");
        }
        return PageRequest.of(page, size, sort);
    }

    @Transactional
    public GateSettingsResponse settings(UUID branchId) {
        requireBranchInOrganization(branchId);
        GateConfiguration configuration = getOrCreateConfiguration(branchId, TenantContext.getOrganizationId());
        return toSettingsResponse(configuration);
    }

    @Transactional
    public GateSettingsResponse updateSettings(UUID branchId, GateSettingsUpdateRequest request, UUID actingUserId) {
        requireBranchInOrganization(branchId);
        GateConfiguration configuration = getOrCreateConfiguration(branchId, TenantContext.getOrganizationId());
        List<String> changed = new ArrayList<>();
        if (request != null) {
            if (request.arrivalStartTime() != null && !request.arrivalStartTime().equals(configuration.getArrivalStartTime())) { configuration.setArrivalStartTime(request.arrivalStartTime()); changed.add("arrivalStartTime"); }
            if (request.expectedArrivalTime() != null && !request.expectedArrivalTime().equals(configuration.getExpectedArrivalTime())) { configuration.setExpectedArrivalTime(request.expectedArrivalTime()); changed.add("expectedArrivalTime"); }
            if (request.gracePeriodMinutes() != null && !request.gracePeriodMinutes().equals(configuration.getGracePeriodMinutes())) { configuration.setGracePeriodMinutes(request.gracePeriodMinutes()); changed.add("gracePeriodMinutes"); }
            if (request.dismissalTime() != null && !request.dismissalTime().equals(configuration.getDismissalTime())) { configuration.setDismissalTime(request.dismissalTime()); changed.add("dismissalTime"); }
            if (request.earlyDepartureMinutes() != null && !request.earlyDepartureMinutes().equals(configuration.getEarlyDepartureMinutes())) { configuration.setEarlyDepartureMinutes(request.earlyDepartureMinutes()); changed.add("earlyDepartureMinutes"); }
            if (request.pickupVerificationRequired() != null && !request.pickupVerificationRequired().equals(configuration.getPickupVerificationRequired())) { configuration.setPickupVerificationRequired(request.pickupVerificationRequired()); changed.add("pickupVerificationRequired"); }
            if (request.pickupCredentialTtlMinutes() != null && !request.pickupCredentialTtlMinutes().equals(configuration.getPickupCredentialTtlMinutes())) { configuration.setPickupCredentialTtlMinutes(request.pickupCredentialTtlMinutes()); changed.add("pickupCredentialTtlMinutes"); }
            if (request.pickupCredentialCodeLength() != null && !request.pickupCredentialCodeLength().equals(configuration.getPickupCredentialCodeLength())) { configuration.setPickupCredentialCodeLength(request.pickupCredentialCodeLength()); changed.add("pickupCredentialCodeLength"); }
            if (request.pickupCredentialSecretLength() != null && !request.pickupCredentialSecretLength().equals(configuration.getPickupCredentialSecretLength())) { configuration.setPickupCredentialSecretLength(request.pickupCredentialSecretLength()); changed.add("pickupCredentialSecretLength"); }
            if (request.collectorVerificationRequired() != null && !request.collectorVerificationRequired().equals(configuration.getCollectorVerificationRequired())) { configuration.setCollectorVerificationRequired(request.collectorVerificationRequired()); changed.add("collectorVerificationRequired"); }
            if (request.parentNotificationsEnabled() != null && !request.parentNotificationsEnabled().equals(configuration.getParentNotificationsEnabled())) { configuration.setParentNotificationsEnabled(request.parentNotificationsEnabled()); changed.add("parentNotificationsEnabled"); }
            if (request.exceptionalReleasePolicy() != null && !request.exceptionalReleasePolicy().equals(configuration.getExceptionalReleasePolicy())) { configuration.setExceptionalReleasePolicy(request.exceptionalReleasePolicy()); changed.add("exceptionalReleasePolicy"); }
            if (request.schoolDayStartTime() != null && !request.schoolDayStartTime().equals(configuration.getSchoolDayStartTime())) { configuration.setSchoolDayStartTime(request.schoolDayStartTime()); changed.add("schoolDayStartTime"); }
            if (request.schoolDayEndTime() != null && !request.schoolDayEndTime().equals(configuration.getSchoolDayEndTime())) { configuration.setSchoolDayEndTime(request.schoolDayEndTime()); changed.add("schoolDayEndTime"); }
            if (request.isActive() != null && !request.isActive().equals(configuration.getActive())) { configuration.setActive(request.isActive()); changed.add("active"); }
        }
        GateConfiguration saved = gateConfigurationRepository.save(configuration);
        if (!changed.isEmpty()) {
            auditService.record(userIdOrNull(actingUserId), branchId, "GATE_SETTINGS_UPDATED", "GATE_CONFIGURATION",
                    saved.getId(), "outcome=SUCCESS; changed=" + String.join(",", changed));
        }
        return toSettingsResponse(saved);
    }

    private GateSettingsResponse toSettingsResponse(GateConfiguration configuration) {
        return new GateSettingsResponse(
                configuration.getId(),
                configuration.getBranch() == null ? null : configuration.getBranch().getId(),
                configuration.getArrivalStartTime(),
                configuration.getExpectedArrivalTime(),
                configuration.getGracePeriodMinutes(),
                configuration.getDismissalTime(),
                configuration.getEarlyDepartureMinutes(),
                configuration.getPickupVerificationRequired(),
                configuration.getPickupCredentialTtlMinutes(),
                configuration.getPickupCredentialCodeLength(),
                configuration.getPickupCredentialSecretLength(),
                configuration.getCollectorVerificationRequired(),
                configuration.getParentNotificationsEnabled(),
                configuration.getExceptionalReleasePolicy(),
                configuration.getSchoolDayStartTime(),
                configuration.getSchoolDayEndTime(),
                configuration.getActive());
    }

    private GateConfiguration getOrCreateConfiguration(UUID branchId, UUID organizationId) {
        return gateConfigurationRepository.findByBranchIdAndOrganizationId(branchId, organizationId)
                .orElseGet(() -> {
                    gateConfigurationRepository.insertDefaultIfMissing(organizationId, branchId);
                    return gateConfigurationRepository.findByBranchIdAndOrganizationId(branchId, organizationId)
                            .orElseThrow(() -> new IllegalStateException(
                                    "Default gate configuration could not be created"));
                });
    }

    private Branch requireBranchInOrganization(UUID branchId) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found");
        }
        return branchRepository.findByIdAndOrganizationId(branchId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found"));
    }

    private ZoneId zoneFor(Branch branch) {
        return branch.getTimezone() == null || branch.getTimezone().isBlank()
                ? ZoneId.of("UTC")
                : ZoneId.of(branch.getTimezone());
    }
}
