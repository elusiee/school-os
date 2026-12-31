package com.empuci.school_mgt_system.modules.hostel.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelOperationsDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BedStatus;
import com.empuci.school_mgt_system.modules.hostel.enums.RoomOperationalStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * H5 — Restricted welfare/safeguarding cases (explicit grant, NO SCHOOL_OWNER bypass,
 * append-only history & access logs, attachments isolated via S1 RestrictedAttachmentService)
 * and facilities inspections & maintenance work-order lifecycle.
 */
@Service
@RequiredArgsConstructor
public class HostelWelfareAndMaintenanceService {

    private final OperationalAccessEvaluator accessEvaluator;
    private final AuthorizationService authorizationService;
    private final HostelWelfareCaseRepository welfareRepository;
    private final HostelWelfareCaseHistoryRepository welfareHistoryRepository;
    private final HostelWelfareAccessLogRepository welfareAccessLogRepository;
    private final HostelInspectionRepository inspectionRepository;
    private final HostelMaintenanceRequestRepository maintenanceRepository;
    private final HostelBuildingRepository buildingRepository;
    private final HostelRoomRepository roomRepository;
    private final HostelBedRepository bedRepository;
    private final RestrictedAttachmentService restrictedAttachmentService;
    private final AuditService auditService;

    // ---------------- Restricted Welfare / Safeguarding ----------------

    @Transactional(transactionManager = "schoolTransactionManager")
    public List<WelfareCaseSummaryResponse> listWelfareCases(UUID orgId, UUID branchId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "HOSTEL_WELFARE_VIEW")) {
            logWelfareAccess(orgId, branchId, null, actor.userId(),
                    HostelWelfareAccessLog.Action.DENIED, HostelWelfareAccessLog.Outcome.DENIED);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing explicit permission: HOSTEL_WELFARE_VIEW");
        }
        logWelfareAccess(orgId, branchId, null, actor.userId(),
                HostelWelfareAccessLog.Action.VIEW_LIST, HostelWelfareAccessLog.Outcome.ALLOWED);
        return welfareRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId).stream()
                .map(c -> new WelfareCaseSummaryResponse(c.getId(), c.getCaseReference(), c.getStudentProfileId(),
                        c.getBuildingId(), c.getCaseType(), c.getSeverity(), c.getStatus(),
                        c.getOccurredAt(), c.getSummary(), c.getCreatedAt()))
                .toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public WelfareCaseDetailResponse getWelfareCase(UUID orgId, UUID branchId, UUID caseId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "HOSTEL_WELFARE_VIEW")) {
            logWelfareAccess(orgId, branchId, caseId, actor.userId(),
                    HostelWelfareAccessLog.Action.DENIED, HostelWelfareAccessLog.Outcome.DENIED);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing explicit permission: HOSTEL_WELFARE_VIEW");
        }
        HostelWelfareCase c = requireCase(orgId, branchId, caseId);
        logWelfareAccess(orgId, branchId, caseId, actor.userId(),
                HostelWelfareAccessLog.Action.VIEW_DETAIL, HostelWelfareAccessLog.Outcome.ALLOWED);
        return toDetail(c);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public WelfareCaseDetailResponse createWelfareCase(UUID orgId, UUID branchId, CreateWelfareCaseRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_WELFARE_CREATE", null, null, false);
        if (request.buildingId() != null) {
            buildingRepository.findByIdAndOrganizationIdAndBranchId(request.buildingId(), orgId, branchId)
                    .orElseThrow(() -> notFound("Hostel building not found in this branch"));
        }
        if (request.roomId() != null) {
            roomRepository.findByIdAndOrganizationIdAndBranchId(request.roomId(), orgId, branchId)
                    .orElseThrow(() -> notFound("Hostel room not found in this branch"));
        }
        String ref = "WLF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        HostelWelfareCase saved = welfareRepository.saveAndFlush(HostelWelfareCase.builder()
                .organizationId(orgId).branchId(branchId).caseReference(ref)
                .studentProfileId(request.studentProfileId())
                .buildingId(request.buildingId()).roomId(request.roomId())
                .caseType(request.caseType().trim().toUpperCase())
                .severity(request.severity() == null ? HostelWelfareCase.Severity.MEDIUM : request.severity())
                .status(HostelWelfareCase.Status.OPEN)
                .occurredAt(request.occurredAt() == null ? Instant.now() : request.occurredAt())
                .locationDetail(cleanOptional(request.locationDetail()))
                .summary(request.summary().trim())
                .narrative(request.narrative().trim())
                .actionsTaken(cleanOptional(request.actionsTaken()))
                .followUpPlan(cleanOptional(request.followUpPlan()))
                .assignedTo(request.assignedTo())
                .retentionUntil(request.retentionUntil())
                .createdBy(actor.userId()).build());

        welfareHistoryRepository.saveAndFlush(HostelWelfareCaseHistory.builder()
                .organizationId(orgId).branchId(branchId).caseId(saved.getId())
                .action("CREATED").fromStatus(null).toStatus(saved.getStatus().name())
                .actorUserId(actor.userId()).build());
        logWelfareAccess(orgId, branchId, saved.getId(), actor.userId(),
                HostelWelfareAccessLog.Action.CREATE, HostelWelfareAccessLog.Outcome.ALLOWED);
        // Never leak welfare narrative into general audit_logs.
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_WELFARE_CASE_CREATED", "HOSTEL_WELFARE_CASE", saved.getId(),
                "ref=" + ref + "; severity=" + saved.getSeverity());
        return toDetail(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public WelfareCaseDetailResponse updateWelfareCase(
            UUID orgId, UUID branchId, UUID caseId, UpdateWelfareCaseRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_WELFARE_UPDATE", null, null, false);
        HostelWelfareCase c = requireCase(orgId, branchId, caseId);
        HostelWelfareCase.Status from = c.getStatus();
        if (request.status() != null) {
            c.setStatus(request.status());
            if (request.status() == HostelWelfareCase.Status.CLOSED && c.getClosedAt() == null) {
                c.setClosedBy(actor.userId());
                c.setClosedAt(Instant.now());
            }
        }
        if (request.severity() != null) c.setSeverity(request.severity());
        if (request.actionsTaken() != null) c.setActionsTaken(cleanOptional(request.actionsTaken()));
        if (request.followUpPlan() != null) c.setFollowUpPlan(cleanOptional(request.followUpPlan()));
        if (request.assignedTo() != null) c.setAssignedTo(request.assignedTo());
        c.setUpdatedBy(actor.userId());
        welfareRepository.saveAndFlush(c);

        welfareHistoryRepository.saveAndFlush(HostelWelfareCaseHistory.builder()
                .organizationId(orgId).branchId(branchId).caseId(c.getId())
                .action("UPDATED").fromStatus(from.name()).toStatus(c.getStatus().name())
                .note(cleanOptional(request.note())).actorUserId(actor.userId()).build());
        logWelfareAccess(orgId, branchId, c.getId(), actor.userId(),
                HostelWelfareAccessLog.Action.UPDATE, HostelWelfareAccessLog.Outcome.ALLOWED);
        return toDetail(c);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RestrictedAttachmentService.RestrictedMetadata uploadWelfareAttachment(
            UUID orgId, UUID branchId, UUID caseId, MultipartFile file) {
        accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_WELFARE_ATTACHMENT_MANAGE", null, null, false);
        HostelWelfareCase c = requireCase(orgId, branchId, caseId);
        return restrictedAttachmentService.upload(
                file, RestrictedAttachmentDomain.HOSTEL_WELFARE,
                "HOSTEL_WELFARE_CASE", c.getId(), branchId, c.getRetentionUntil());
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public List<RestrictedAttachmentService.RestrictedMetadata> listWelfareAttachments(
            UUID orgId, UUID branchId, UUID caseId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "HOSTEL_WELFARE_ATTACHMENT_VIEW")) {
            logWelfareAccess(orgId, branchId, caseId, actor.userId(),
                    HostelWelfareAccessLog.Action.DENIED, HostelWelfareAccessLog.Outcome.DENIED);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Missing explicit permission: HOSTEL_WELFARE_ATTACHMENT_VIEW");
        }
        requireCase(orgId, branchId, caseId);
        return restrictedAttachmentService.listForOwner(
                RestrictedAttachmentDomain.HOSTEL_WELFARE, "HOSTEL_WELFARE_CASE", caseId, branchId);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RestrictedAttachmentService.RestrictedContent downloadWelfareAttachment(
            UUID orgId, UUID branchId, UUID caseId, UUID attachmentId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "HOSTEL_WELFARE_ATTACHMENT_VIEW")) {
            logWelfareAccess(orgId, branchId, caseId, actor.userId(),
                    HostelWelfareAccessLog.Action.DENIED, HostelWelfareAccessLog.Outcome.DENIED);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Missing explicit permission: HOSTEL_WELFARE_ATTACHMENT_VIEW");
        }
        requireCase(orgId, branchId, caseId);
        RestrictedAttachmentService.RestrictedContent content = restrictedAttachmentService.download(
                attachmentId, RestrictedAttachmentDomain.HOSTEL_WELFARE, branchId);
        logWelfareAccess(orgId, branchId, caseId, actor.userId(),
                HostelWelfareAccessLog.Action.ATTACHMENT_ACCESS, HostelWelfareAccessLog.Outcome.ALLOWED);
        return content;
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<HostelWelfareAccessLog> listWelfareAccessLogs(UUID orgId, UUID branchId, UUID caseId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "HOSTEL_WELFARE_VIEW")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Missing explicit permission: HOSTEL_WELFARE_VIEW");
        }
        requireCase(orgId, branchId, caseId);
        return welfareAccessLogRepository
                .findByOrganizationIdAndBranchIdAndCaseIdOrderByCreatedAtDesc(orgId, branchId, caseId);
    }

    // ---------------- Inspections & Maintenance ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<InspectionResponse> listInspections(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_MAINTENANCE_VIEW");
        return inspectionRepository.findByOrganizationIdAndBranchIdOrderByInspectedAtDesc(orgId, branchId)
                .stream().map(i -> new InspectionResponse(i.getId(), i.getBuildingId(), i.getRoomId(),
                        i.getBedId(), i.getInspectionType(), i.getOutcome(), i.getFindings(),
                        i.getInspectedBy(), i.getInspectedAt())).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public InspectionResponse recordInspection(UUID orgId, UUID branchId, CreateInspectionRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_INSPECTION_MANAGE",
                ResourceType.HOSTEL_BUILDING, request.buildingId(), false);
        buildingRepository.findByIdAndOrganizationIdAndBranchId(request.buildingId(), orgId, branchId)
                .orElseThrow(() -> notFound("Hostel building not found in this branch"));
        HostelInspection saved = inspectionRepository.saveAndFlush(HostelInspection.builder()
                .organizationId(orgId).branchId(branchId).buildingId(request.buildingId())
                .roomId(request.roomId()).bedId(request.bedId())
                .inspectionType(request.inspectionType().trim().toUpperCase())
                .outcome(request.outcome()).findings(cleanOptional(request.findings()))
                .inspectedBy(actor.userId()).inspectedAt(Instant.now()).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_INSPECTION_RECORDED", "HOSTEL_INSPECTION", saved.getId(),
                "outcome=" + saved.getOutcome());
        return new InspectionResponse(saved.getId(), saved.getBuildingId(), saved.getRoomId(),
                saved.getBedId(), saved.getInspectionType(), saved.getOutcome(), saved.getFindings(),
                saved.getInspectedBy(), saved.getInspectedAt());
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<MaintenanceResponse> listMaintenance(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_MAINTENANCE_VIEW");
        return maintenanceRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId)
                .stream().map(this::toMaintenanceResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MaintenanceResponse createMaintenance(UUID orgId, UUID branchId, CreateMaintenanceRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_MAINTENANCE_MANAGE",
                ResourceType.HOSTEL_BUILDING, request.buildingId(), false);
        buildingRepository.findByIdAndOrganizationIdAndBranchId(request.buildingId(), orgId, branchId)
                .orElseThrow(() -> notFound("Hostel building not found in this branch"));

        boolean blocks = Boolean.TRUE.equals(request.blocksCapacity());
        if (blocks && request.bedId() != null) {
            HostelBed bed = bedRepository.findByIdForUpdate(request.bedId(), orgId, branchId)
                    .orElseThrow(() -> notFound("Hostel bed not found in this branch"));
            if (bed.getStatus() == BedStatus.OCCUPIED || bed.getStatus() == BedStatus.RESERVED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cannot mark an occupied/reserved bed under maintenance. Transfer or end allocation first.");
            }
            bed.setStatus(BedStatus.MAINTENANCE);
            bedRepository.saveAndFlush(bed);
        } else if (blocks && request.roomId() != null) {
            HostelRoom room = roomRepository.findByIdAndOrganizationIdAndBranchId(request.roomId(), orgId, branchId)
                    .orElseThrow(() -> notFound("Hostel room not found in this branch"));
            boolean occupied = bedRepository.findByOrganizationIdAndBranchIdAndRoomIdOrderByBedCodeAsc(orgId, branchId, room.getId())
                    .stream().anyMatch(b -> b.getStatus() == BedStatus.OCCUPIED || b.getStatus() == BedStatus.RESERVED);
            if (occupied) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cannot mark a room with occupied/reserved beds under maintenance.");
            }
            room.setOperationalStatus(RoomOperationalStatus.MAINTENANCE);
            roomRepository.saveAndFlush(room);
        }

        HostelMaintenanceRequest saved = maintenanceRepository.saveAndFlush(HostelMaintenanceRequest.builder()
                .organizationId(orgId).branchId(branchId).buildingId(request.buildingId())
                .roomId(request.roomId()).bedId(request.bedId())
                .title(request.title().trim()).description(request.description().trim())
                .priority(request.priority() == null ? HostelMaintenanceRequest.Priority.MEDIUM : request.priority())
                .status(HostelMaintenanceRequest.Status.OPEN)
                .blocksCapacity(blocks).reportedBy(actor.userId())
                .estimatedCost(request.estimatedCost()).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_MAINTENANCE_CREATED", "HOSTEL_MAINTENANCE_REQUEST", saved.getId(),
                "priority=" + saved.getPriority() + "; blocksCapacity=" + blocks);
        return toMaintenanceResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MaintenanceResponse updateMaintenance(
            UUID orgId, UUID branchId, UUID requestId, UpdateMaintenanceRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_MAINTENANCE_MANAGE", null, null, false);
        HostelMaintenanceRequest m = maintenanceRepository.findByIdAndOrganizationIdAndBranchId(requestId, orgId, branchId)
                .orElseThrow(() -> notFound("Maintenance request not found in this branch"));

        if (request.status() != null) {
            m.setStatus(request.status());
            if (request.status() == HostelMaintenanceRequest.Status.COMPLETED && m.getCompletedAt() == null) {
                m.setCompletedBy(actor.userId());
                m.setCompletedAt(Instant.now());
            }
        }
        if (request.assignedTo() != null) m.setAssignedTo(request.assignedTo());
        if (request.actualCost() != null) m.setActualCost(request.actualCost());
        if (request.resolutionNotes() != null) m.setResolutionNotes(cleanOptional(request.resolutionNotes()));

        if (Boolean.TRUE.equals(request.clearForUse()) && !Boolean.TRUE.equals(m.getClearedForUse())) {
            if (m.getStatus() != HostelMaintenanceRequest.Status.COMPLETED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Maintenance must be COMPLETED before clearing bed/room back into usable capacity.");
            }
            m.setClearedForUse(true);
            m.setClearedBy(actor.userId());
            m.setClearedAt(Instant.now());
            if (Boolean.TRUE.equals(m.getBlocksCapacity())) {
                if (m.getBedId() != null) {
                    bedRepository.findByIdForUpdate(m.getBedId(), orgId, branchId).ifPresent(bed -> {
                        if (bed.getStatus() == BedStatus.MAINTENANCE) {
                            bed.setStatus(BedStatus.AVAILABLE);
                            bedRepository.saveAndFlush(bed);
                        }
                    });
                } else if (m.getRoomId() != null) {
                    roomRepository.findByIdAndOrganizationIdAndBranchId(m.getRoomId(), orgId, branchId).ifPresent(room -> {
                        if (room.getOperationalStatus() == RoomOperationalStatus.MAINTENANCE) {
                            room.setOperationalStatus(RoomOperationalStatus.ACTIVE);
                            roomRepository.saveAndFlush(room);
                        }
                    });
                }
            }
        }

        maintenanceRepository.saveAndFlush(m);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_MAINTENANCE_UPDATED", "HOSTEL_MAINTENANCE_REQUEST", m.getId(),
                "status=" + m.getStatus() + "; cleared=" + Boolean.TRUE.equals(m.getClearedForUse()));
        return toMaintenanceResponse(m);
    }

    private HostelWelfareCase requireCase(UUID orgId, UUID branchId, UUID caseId) {
        return welfareRepository.findByIdAndOrganizationIdAndBranchId(caseId, orgId, branchId)
                .orElseThrow(() -> notFound("Welfare case not found"));
    }

    private void logWelfareAccess(UUID orgId, UUID branchId, UUID caseId, UUID actorId,
                                  HostelWelfareAccessLog.Action action, HostelWelfareAccessLog.Outcome outcome) {
        welfareAccessLogRepository.saveAndFlush(HostelWelfareAccessLog.builder()
                .organizationId(orgId).branchId(branchId).caseId(caseId)
                .actorUserId(actorId).action(action).outcome(outcome).build());
    }

    private WelfareCaseDetailResponse toDetail(HostelWelfareCase c) {
        return new WelfareCaseDetailResponse(c.getId(), c.getCaseReference(), c.getStudentProfileId(),
                c.getBuildingId(), c.getRoomId(), c.getCaseType(), c.getSeverity(), c.getStatus(),
                c.getOccurredAt(), c.getLocationDetail(), c.getSummary(), c.getNarrative(),
                c.getActionsTaken(), c.getFollowUpPlan(), c.getAssignedTo(), c.getCreatedBy(),
                c.getClosedBy(), c.getClosedAt(), c.getRetentionUntil(), c.getCreatedAt(), c.getUpdatedAt());
    }

    private MaintenanceResponse toMaintenanceResponse(HostelMaintenanceRequest m) {
        return new MaintenanceResponse(m.getId(), m.getBuildingId(), m.getRoomId(), m.getBedId(),
                m.getTitle(), m.getDescription(), m.getPriority(), m.getStatus(),
                Boolean.TRUE.equals(m.getBlocksCapacity()), m.getReportedBy(), m.getAssignedTo(),
                m.getEstimatedCost(), m.getActualCost(), m.getResolutionNotes(),
                Boolean.TRUE.equals(m.getClearedForUse()), m.getClearedBy(), m.getClearedAt(),
                m.getCreatedAt(), m.getUpdatedAt());
    }

    private static String cleanOptional(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private static ResponseStatusException notFound(String m) { return new ResponseStatusException(HttpStatus.NOT_FOUND, m); }
}
