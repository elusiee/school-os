package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentGateAuthorizationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentGateSummaryResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentGateTimelineItem;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentPickupCredentialResponse;
import com.empuci.school_mgt_system.modules.gate.entity.GateEvent;
import com.empuci.school_mgt_system.modules.gate.entity.PickupAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.PickupReleaseRecord;
import com.empuci.school_mgt_system.modules.gate.entity.PickupCredential;
import com.empuci.school_mgt_system.modules.gate.enums.PickupAuthorizationStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialType;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupCredentialRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupReleaseRecordRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ParentGateService {

    private static final int MAX_TIMELINE_ITEMS = 100;

    private final ParentPortalAccessService parentPortalAccessService;
    private final StudentProfileRepository studentProfileRepository;
    private final GateEventRepository gateEventRepository;
    private final PickupAuthorizationRepository pickupAuthorizationRepository;
    private final PickupCredentialRepository pickupCredentialRepository;
    private final PickupReleaseRecordRepository pickupReleaseRecordRepository;
    private final AssetService assetService;
    private final PickupCredentialSecretCipher credentialSecretCipher;

    @Transactional(readOnly = true)
    public ParentGateSummaryResponse summary(UUID studentId, UUID parentUserId) {
        StudentProfile student = requireLinkedStudent(studentId, parentUserId);
        Branch branch = student.getBranch();
        if (branch == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }

        Instant now = Instant.now();
        ZoneId zone = zoneFor(branch);
        LocalDate schoolDate = now.atZone(zone).toLocalDate();
        Instant dayStart = schoolDate.atStartOfDay(zone).toInstant();
        Instant nextDay = schoolDate.plusDays(1).atStartOfDay(zone).toInstant();
        List<GateEvent> today = gateEventRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileIdAndEventTimeGreaterThanEqualAndEventTimeLessThanOrderByEventTimeDesc(
                        organizationId(), branch.getId(), student.getId(), dayStart, nextDay,
                        PageRequest.of(0, MAX_TIMELINE_ITEMS))
                .getContent();

        Instant arrivalAt = null;
        Instant departureAt = null;
        String arrivalClassification = null;
        for (GateEvent event : today) {
            if (event.getEventType().name().equals("ARRIVAL") && arrivalAt == null) {
                arrivalAt = event.getEventTime();
                arrivalClassification = event.getClassification() == null ? null : event.getClassification().name();
            } else if ((event.getEventType().name().equals("DEPARTURE")
                    || event.getEventType().name().equals("EXCEPTIONAL_RELEASE")) && departureAt == null) {
                departureAt = event.getEventTime();
            }
        }

        GateEvent latest = gateEventRepository
                .findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                        organizationId(), branch.getId(), student.getId())
                .orElse(null);
        return new ParentGateSummaryResponse(
                student.getId(), student.getFirstName(), student.getLastName(), student.getAdmissionNumber(),
                student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName(),
                branch.getName(), latest != null && latest.getEventType().name().equals("ARRIVAL") ? "INSIDE" : "OUTSIDE",
                arrivalAt, departureAt, arrivalClassification, latest == null ? null : latest.getEventTime(),
                zone.getId(),
                "/parents/me/gate/children/" + student.getId() + "/photo");
    }

    @Transactional(readOnly = true)
    public List<ParentGateTimelineItem> timeline(UUID studentId, UUID parentUserId, Instant from, Instant to) {
        StudentProfile student = requireLinkedStudent(studentId, parentUserId);
        Branch branch = student.getBranch();
        Instant end = to == null ? Instant.now().plusSeconds(1) : to;
        Instant start = from == null ? end.minusSeconds(30L * 24 * 60 * 60) : from;
        if (!start.isBefore(end) || start.isBefore(end.minusSeconds(366L * 24 * 60 * 60))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Timeline range must be valid and no longer than 366 days");
        }

        UUID organizationId = organizationId();
        List<ParentGateTimelineItem> items = new ArrayList<>();
        List<GateEvent> movements = gateEventRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileIdAndEventTimeGreaterThanEqualAndEventTimeLessThanOrderByEventTimeDesc(
                        organizationId, branch.getId(), student.getId(), start, end,
                        PageRequest.of(0, MAX_TIMELINE_ITEMS))
                .getContent();
        for (GateEvent event : movements) {
            String eventType = event.getEventType().name();
            if ("ARRIVAL".equals(eventType) && event.getClassification() != null
                    && "LATE".equals(event.getClassification().name())) {
                eventType = "LATE_ARRIVAL";
            }
            items.add(new ParentGateTimelineItem(event.getId(), eventType, event.getEventTime(), null,
                    event.getClassification() == null ? null : event.getClassification().name(), null, null));
        }

        List<PickupAuthorization> authorizations = pickupAuthorizationRepository
                .findParentStudentAuthorizations(organizationId, branch.getId(), parentUserId, student.getId(), start, end,
                        PageRequest.of(0, MAX_TIMELINE_ITEMS))
                .getContent();
        for (PickupAuthorization authorization : authorizations) {
            if (authorization.getCreatedAt() != null
                    && !authorization.getCreatedAt().isBefore(start)
                    && authorization.getCreatedAt().isBefore(end)) {
                items.add(new ParentGateTimelineItem(authorization.getId(), "PICKUP_AUTHORIZATION_CREATED",
                        authorization.getCreatedAt(), authorization.getAuthorizationStatus().name(), null,
                        authorization.getCollectorName(), authorization.getCollectorRelationship()));
            }
            if (authorization.getCancelledAt() != null
                    && !authorization.getCancelledAt().isBefore(start)
                    && authorization.getCancelledAt().isBefore(end)) {
                items.add(new ParentGateTimelineItem(authorization.getId(), "PICKUP_AUTHORIZATION_CANCELLED",
                        authorization.getCancelledAt(), authorization.getAuthorizationStatus().name(), null,
                        authorization.getCollectorName(), authorization.getCollectorRelationship()));
            }
        }

        List<PickupReleaseRecord> releases = pickupReleaseRecordRepository
                .findParentStudentReleases(organizationId, parentUserId, student.getId(), start, end,
                        PageRequest.of(0, MAX_TIMELINE_ITEMS));
        for (PickupReleaseRecord release : releases) {
            items.add(new ParentGateTimelineItem(release.getId(),
                    "EXCEPTIONAL".equals(release.getStatus().name()) ? "EXCEPTIONAL_RELEASE" : "CHILD_RELEASED",
                    release.getReleaseTime(), release.getStatus().name(), null,
                    release.getCollectorName(), null));
        }

        return items.stream()
                .filter(item -> item.eventTime() != null)
                .sorted(Comparator.comparing(ParentGateTimelineItem::eventTime).reversed())
                .limit(MAX_TIMELINE_ITEMS)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ParentGateAuthorizationResponse> authorizations(
            UUID studentId, UUID parentUserId, int page, int size) {
        StudentProfile student = requireLinkedStudent(studentId, parentUserId);
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be non-negative and size must be 1 to 100");
        }
        UUID organizationId = organizationId();
        Instant now = Instant.now();
        return pickupAuthorizationRepository
                .findByOrganizationIdAndBranchIdAndParentUserIdAndStudentProfileIdOrderByCreatedAtDesc(
                        organizationId, student.getBranch().getId(), parentUserId, student.getId(),
                        PageRequest.of(page, size))
                .map(authorization -> new ParentGateAuthorizationResponse(
                        authorization.getId(), student.getId(), authorization.getAuthorizationType().name(),
                        authorization.getCollectorName(), authorization.getCollectorRelationship(),
                        authorization.getCollectorPhone(), displayStatus(authorization),
                        authorization.getValidFrom(), authorization.getExpiresAt(), authorization.getCreatedAt(),
                        authorization.getCancelledAt(),
                        pickupCredentialRepository.existsRecoverableForParent(
                                authorization.getId(), organizationId, student.getBranch().getId(),
                                parentUserId, student.getId(), PickupAuthorizationStatus.ACTIVE,
                                PickupCredentialStatus.ACTIVE, PickupCredentialType.PICKUP_QR,
                                now, GatePickupService.MAX_FAILED_ATTEMPTS)))
                .getContent();
    }

    @Transactional
    public ParentPickupCredentialResponse credential(
            UUID studentId, UUID authorizationId, UUID parentUserId) {
        StudentProfile student = requireLinkedStudent(studentId, parentUserId);
        Branch branch = student.getBranch();
        if (branch == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Pickup credential is unavailable");
        }
        UUID organizationId = organizationId();
        PickupCredential credential = pickupCredentialRepository.findRecoverableForParent(
                        authorizationId, organizationId, branch.getId(), parentUserId, student.getId(),
                        PickupAuthorizationStatus.ACTIVE, PickupCredentialStatus.ACTIVE,
                        PickupCredentialType.PICKUP_QR, Instant.now(), GatePickupService.MAX_FAILED_ATTEMPTS)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Pickup credential is unavailable"));
        String associatedData = PickupCredentialSecretCipher.associatedData(
                organizationId, branch.getId(), authorizationId, credential.getCredentialId());
        String secret = credentialSecretCipher.decrypt(credential.getEncryptedSecret(), associatedData);
        return new ParentPickupCredentialResponse(
                credential.getCredentialId(), secret, credential.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public AssetService.AssetContent photo(UUID studentId, UUID parentUserId) {
        StudentProfile student = requireLinkedStudent(studentId, parentUserId);
        if (student.getProfilePhotoAssetId() == null || student.getBranch() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student photo not found");
        }
        return assetService.studentPhotoContent(
                student.getProfilePhotoAssetId(), organizationId(), student.getBranch().getId());
    }

    private StudentProfile requireLinkedStudent(UUID studentId, UUID parentUserId) {
        UUID organizationId = organizationId();
        if (studentId == null || parentUserId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student is required");
        }
        parentPortalAccessService.requireChildAccess(parentUserId, organizationId, studentId);
        return studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId)
                .filter(student -> !Boolean.TRUE.equals(student.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
    }

    private UUID organizationId() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        return organizationId;
    }

    private ZoneId zoneFor(Branch branch) {
        return branch.getTimezone() == null || branch.getTimezone().isBlank()
                ? ZoneId.of("UTC") : ZoneId.of(branch.getTimezone());
    }

    private String displayStatus(PickupAuthorization authorization) {
        if (authorization.getAuthorizationStatus().name().equals("ACTIVE")
                && authorization.getExpiresAt() != null
                && !authorization.getExpiresAt().isAfter(Instant.now())) {
            return "EXPIRED";
        }
        return authorization.getAuthorizationStatus().name();
    }
}
