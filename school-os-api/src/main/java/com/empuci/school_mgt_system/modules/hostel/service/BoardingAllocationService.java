package com.empuci.school_mgt_system.modules.hostel.service;

import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyService;
import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutbox;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.*;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BoardingAllocationService {

    private static final LocalDate OPEN_END = LocalDate.of(9999, 12, 31);
    private static final List<BoardingAllocationStatus> OCCUPYING_STATUSES = List.of(
            BoardingAllocationStatus.APPROVED,
            BoardingAllocationStatus.SCHEDULED,
            BoardingAllocationStatus.ACTIVE
    );

    private final OperationalAccessEvaluator accessEvaluator;
    private final BoardingCategoryRepository categoryRepository;
    private final BoardingAllocationRepository allocationRepository;
    private final BoardingAllocationHistoryRepository historyRepository;
    private final BoardingTransferRepository transferRepository;
    private final HostelBuildingRepository buildingRepository;
    private final HostelRoomRepository roomRepository;
    private final HostelBedRepository bedRepository;
    private final StudentProfileRepository studentRepository;
    private final AcademicSessionRepository sessionRepository;
    private final TermRepository termRepository;
    private final AuditService auditService;
    private final DomainIdempotencyService idempotencyService;
    private final DomainEventOutboxService outboxService;

    // ---------------- Categories ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<BoardingCategoryResponse> listCategories(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_ALLOCATION_VIEW");
        return categoryRepository.findAvailableForBranch(orgId, branchId).stream()
                .map(this::toCategoryResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public BoardingCategoryResponse createCategory(UUID orgId, UUID branchId, CreateBoardingCategoryRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE", null, null, false);
        String code = request.code().trim().toUpperCase();
        UUID scopedBranch = Boolean.TRUE.equals(request.branchScoped()) ? branchId : null;
        BoardingCategory saved;
        try {
            saved = categoryRepository.saveAndFlush(BoardingCategory.builder()
                    .organizationId(orgId)
                    .branchId(scopedBranch)
                    .code(code)
                    .name(request.name().trim())
                    .categoryType(request.categoryType())
                    .description(cleanOptional(request.description()))
                    .requiresGuardianAuthorisation(request.requiresGuardianAuthorisation() == null
                            ? true : request.requiresGuardianAuthorisation())
                    .requiresPlannedEndDate(request.requiresPlannedEndDate() == null
                            ? request.categoryType() != BoardingCategoryType.FULL_TIME
                            : request.requiresPlannedEndDate())
                    .maxDurationDays(request.maxDurationDays())
                    .active(true)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Boarding category code already exists: " + code);
        }
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_CATEGORY_CREATED", "BOARDING_CATEGORY", saved.getId(),
                "code=" + code + "; type=" + request.categoryType());
        return toCategoryResponse(saved);
    }

    // ---------------- Allocations ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<AllocationResponse> listAllocations(UUID orgId, UUID branchId, BoardingAllocationStatus status, UUID studentId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_ALLOCATION_VIEW");
        List<BoardingAllocation> rows;
        if (studentId != null) {
            rows = allocationRepository.findByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEffectiveStartDateDesc(
                    orgId, branchId, studentId);
        } else if (status != null) {
            rows = allocationRepository.findByOrganizationIdAndBranchIdAndStatusOrderByCreatedAtDesc(orgId, branchId, status);
        } else {
            rows = allocationRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId);
        }
        return rows.stream().map(this::toAllocationResponse).toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<AllocationHistoryResponse> history(UUID orgId, UUID branchId, UUID allocationId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_ALLOCATION_VIEW");
        requireAllocation(orgId, branchId, allocationId);
        return historyRepository
                .findByOrganizationIdAndBranchIdAndAllocationIdOrderByCreatedAtDesc(orgId, branchId, allocationId)
                .stream()
                .map(h -> new AllocationHistoryResponse(
                        h.getId(), h.getAllocationId(), h.getAction(), h.getFromStatus(), h.getToStatus(),
                        h.getFromBedId(), h.getToBedId(), h.getEffectiveDate(),
                        h.getReason(), h.getActorUserId(), h.getDetails(), h.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<TransferResponse> studentTransfers(UUID orgId, UUID branchId, UUID studentId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_ALLOCATION_VIEW");
        return transferRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileIdOrderByTransferDateDesc(orgId, branchId, studentId)
                .stream()
                .map(t -> new TransferResponse(
                        t.getId(), t.getStudentProfileId(), t.getFromAllocationId(), t.getToAllocationId(),
                        t.getFromBedId(), t.getToBedId(), t.getTransferDate(), t.getReason(),
                        t.getTransferredBy(), t.getCreatedAt()))
                .toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse createAllocation(UUID orgId, UUID branchId, CreateAllocationRequest request, String idempotencyKey) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_CREATE", null, null, false);

        DomainIdempotencyService.ClaimResult claim = null;
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            String canonical = request.studentProfileId() + "|" + request.boardingCategoryId() + "|"
                    + request.bedId() + "|" + request.effectiveStartDate() + "|" + request.plannedEndDate();
            claim = idempotencyService.claimOrReplay(
                    orgId, branchId, "HOSTEL", "ALLOCATION_CREATE", idempotencyKey, actor.userId(),
                    canonical, Duration.ofDays(7));
            if (claim.replay() && claim.operation().getResourceId() != null) {
                return toAllocationResponse(requireAllocation(orgId, branchId, claim.operation().getResourceId()));
            }
        }

        StudentProfile student = studentRepository.findByIdAndBranchIdAndOrganizationId(
                        request.studentProfileId(), branchId, orgId)
                .filter(s -> !Boolean.TRUE.equals(s.getIsArchived()))
                .orElseThrow(() -> notFound("Student not found in this branch"));
        if (student.getEnrollmentStatus() != EnrollmentStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only active students may be allocated accommodation");
        }

        BoardingCategory category = requireActiveCategory(orgId, branchId, request.boardingCategoryId());
        validateCategoryDates(category, request.effectiveStartDate(), request.plannedEndDate());
        validateAcademicLinks(orgId, request.academicSessionId(), request.termId());

        HostelBed bed = lockBed(orgId, branchId, request.bedId());
        HostelRoom room = requireUsableBedAndRoom(orgId, branchId, bed, null);

        BoardingAllocationStatus initialStatus = Boolean.TRUE.equals(request.submitImmediately())
                ? (Boolean.TRUE.equals(category.getRequiresGuardianAuthorisation())
                        ? BoardingAllocationStatus.PENDING_GUARDIAN_AUTH
                        : BoardingAllocationStatus.PENDING_APPROVAL)
                : BoardingAllocationStatus.DRAFT;

        BoardingAllocation saved = allocationRepository.saveAndFlush(BoardingAllocation.builder()
                .organizationId(orgId)
                .branchId(branchId)
                .studentProfileId(student.getId())
                .boardingCategoryId(category.getId())
                .buildingId(room.getBuildingId())
                .roomId(room.getId())
                .bedId(bed.getId())
                .academicSessionId(request.academicSessionId())
                .termId(request.termId())
                .effectiveStartDate(request.effectiveStartDate())
                .plannedEndDate(request.plannedEndDate())
                .status(initialStatus)
                .guardianAuthRequired(Boolean.TRUE.equals(category.getRequiresGuardianAuthorisation()))
                .requestedBy(actor.userId())
                .reason(cleanOptional(request.reason()))
                .build());

        recordHistory(saved, BoardingAllocationHistoryAction.CREATED, null, initialStatus,
                null, bed.getId(), saved.getEffectiveStartDate(), saved.getReason(), actor.userId(),
                "category=" + category.getCode());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_CREATED", "BOARDING_ALLOCATION", saved.getId(),
                "studentId=" + student.getId() + "; bedId=" + bed.getId() + "; status=" + initialStatus);
        enqueueEvent(saved, "HOSTEL_ALLOCATION_CREATED", actor.userId(),
                "hostel-alloc-create-" + saved.getId(),
                "{\"allocationId\":\"" + saved.getId() + "\",\"status\":\"" + initialStatus + "\"}");

        if (claim != null) {
            idempotencyService.complete(claim.operation().getId(), 201,
                    "{\"allocationId\":\"" + saved.getId() + "\"}", saved.getId());
        }
        return toAllocationResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse submit(UUID orgId, UUID branchId, UUID allocationId) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_CREATE", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() != BoardingAllocationStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only DRAFT allocations can be submitted");
        }
        BoardingAllocationStatus from = alloc.getStatus();
        BoardingAllocationStatus to = Boolean.TRUE.equals(alloc.getGuardianAuthRequired())
                && alloc.getGuardianAuthorisedAt() == null
                ? BoardingAllocationStatus.PENDING_GUARDIAN_AUTH
                : BoardingAllocationStatus.PENDING_APPROVAL;
        alloc.setStatus(to);
        allocationRepository.saveAndFlush(alloc);
        recordHistory(alloc, BoardingAllocationHistoryAction.SUBMITTED, from, to,
                alloc.getBedId(), alloc.getBedId(), alloc.getEffectiveStartDate(), null, actor.userId(), null);
        return toAllocationResponse(alloc);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse recordGuardianAuthorisation(
            UUID orgId, UUID branchId, UUID allocationId, GuardianAuthorisationRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_APPROVE", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() != BoardingAllocationStatus.PENDING_GUARDIAN_AUTH
                && alloc.getStatus() != BoardingAllocationStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Guardian authorisation is not applicable in status " + alloc.getStatus());
        }
        BoardingAllocationStatus from = alloc.getStatus();
        alloc.setGuardianAuthorisedByName(request.authorisedByName().trim());
        alloc.setGuardianAuthorisedAt(Instant.now());
        alloc.setGuardianAuthNote(cleanOptional(request.note()));
        alloc.setStatus(BoardingAllocationStatus.PENDING_APPROVAL);
        allocationRepository.saveAndFlush(alloc);

        recordHistory(alloc, BoardingAllocationHistoryAction.GUARDIAN_AUTHORISED, from, alloc.getStatus(),
                alloc.getBedId(), alloc.getBedId(), LocalDate.now(), cleanOptional(request.note()), actor.userId(),
                "authorisedBy=" + alloc.getGuardianAuthorisedByName());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_GUARDIAN_AUTHORISED", "BOARDING_ALLOCATION", alloc.getId(), "status=" + alloc.getStatus());
        return toAllocationResponse(alloc);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse approve(UUID orgId, UUID branchId, UUID allocationId) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_APPROVE", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() != BoardingAllocationStatus.PENDING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Allocation must be PENDING_APPROVAL before approval");
        }
        if (Boolean.TRUE.equals(alloc.getGuardianAuthRequired()) && alloc.getGuardianAuthorisedAt() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Guardian authorisation is required before approval");
        }

        HostelBed bed = lockBed(orgId, branchId, alloc.getBedId());
        requireUsableBedAndRoom(orgId, branchId, bed, alloc.getId());
        LocalDate end = alloc.getPlannedEndDate() == null ? OPEN_END : alloc.getPlannedEndDate();
        ensureNoOverlap(orgId, bed.getId(), alloc.getStudentProfileId(), alloc.getId(), alloc.getEffectiveStartDate(), end);

        BoardingAllocationStatus from = alloc.getStatus();
        boolean startsNow = !alloc.getEffectiveStartDate().isAfter(LocalDate.now());
        BoardingAllocationStatus to = startsNow ? BoardingAllocationStatus.ACTIVE : BoardingAllocationStatus.SCHEDULED;

        alloc.setStatus(to);
        alloc.setApprovedBy(actor.userId());
        alloc.setApprovedAt(Instant.now());
        try {
            allocationRepository.saveAndFlush(alloc);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Concurrent allocation conflict: bed or student already has an overlapping allocation.");
        }

        bed.setStatus(startsNow ? BedStatus.OCCUPIED : BedStatus.RESERVED);
        bedRepository.saveAndFlush(bed);

        recordHistory(alloc, startsNow ? BoardingAllocationHistoryAction.ACTIVATED : BoardingAllocationHistoryAction.SCHEDULED,
                from, to, bed.getId(), bed.getId(), alloc.getEffectiveStartDate(), null, actor.userId(), null);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_APPROVED", "BOARDING_ALLOCATION", alloc.getId(),
                "bedId=" + bed.getId() + "; status=" + to);
        enqueueEvent(alloc, "HOSTEL_ALLOCATION_APPROVED", actor.userId(),
                "hostel-alloc-approve-" + alloc.getId(),
                "{\"allocationId\":\"" + alloc.getId() + "\",\"status\":\"" + to + "\"}");
        return toAllocationResponse(alloc);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse activate(UUID orgId, UUID branchId, UUID allocationId) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_APPROVE", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() != BoardingAllocationStatus.SCHEDULED
                && alloc.getStatus() != BoardingAllocationStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only SCHEDULED or APPROVED allocations can be activated");
        }
        HostelBed bed = lockBed(orgId, branchId, alloc.getBedId());
        BoardingAllocationStatus from = alloc.getStatus();
        alloc.setStatus(BoardingAllocationStatus.ACTIVE);
        allocationRepository.saveAndFlush(alloc);
        bed.setStatus(BedStatus.OCCUPIED);
        bedRepository.saveAndFlush(bed);

        recordHistory(alloc, BoardingAllocationHistoryAction.ACTIVATED, from, BoardingAllocationStatus.ACTIVE,
                bed.getId(), bed.getId(), LocalDate.now(), null, actor.userId(), null);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_ACTIVATED", "BOARDING_ALLOCATION", alloc.getId(), "bedId=" + bed.getId());
        return toAllocationResponse(alloc);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse reject(UUID orgId, UUID branchId, UUID allocationId, ReasonRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_APPROVE", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() != BoardingAllocationStatus.PENDING_APPROVAL
                && alloc.getStatus() != BoardingAllocationStatus.PENDING_GUARDIAN_AUTH) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Allocation cannot be rejected from status " + alloc.getStatus());
        }
        BoardingAllocationStatus from = alloc.getStatus();
        alloc.setStatus(BoardingAllocationStatus.REJECTED);
        alloc.setEndReason(request.reason().trim());
        allocationRepository.saveAndFlush(alloc);

        recordHistory(alloc, BoardingAllocationHistoryAction.REJECTED, from, BoardingAllocationStatus.REJECTED,
                alloc.getBedId(), null, LocalDate.now(), request.reason().trim(), actor.userId(), null);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_REJECTED", "BOARDING_ALLOCATION", alloc.getId(), "reason=" + request.reason().trim());
        return toAllocationResponse(alloc);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse cancel(UUID orgId, UUID branchId, UUID allocationId, ReasonRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_END", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus().isTerminal() || alloc.getStatus() == BoardingAllocationStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "ACTIVE or terminal allocations cannot be cancelled. Use End Allocation instead.");
        }
        BoardingAllocationStatus from = alloc.getStatus();
        alloc.setStatus(BoardingAllocationStatus.CANCELLED);
        alloc.setEndReason(request.reason().trim());
        alloc.setEndedBy(actor.userId());
        alloc.setEndedAt(Instant.now());
        allocationRepository.saveAndFlush(alloc);

        if (from.occupiesBed()) {
            HostelBed bed = lockBed(orgId, branchId, alloc.getBedId());
            if (bed.getStatus() == BedStatus.RESERVED || bed.getStatus() == BedStatus.OCCUPIED) {
                bed.setStatus(BedStatus.AVAILABLE);
                bedRepository.saveAndFlush(bed);
            }
        }
        recordHistory(alloc, BoardingAllocationHistoryAction.CANCELLED, from, BoardingAllocationStatus.CANCELLED,
                alloc.getBedId(), null, LocalDate.now(), request.reason().trim(), actor.userId(), null);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_CANCELLED", "BOARDING_ALLOCATION", alloc.getId(), "reason=" + request.reason().trim());
        return toAllocationResponse(alloc);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse extend(UUID orgId, UUID branchId, UUID allocationId, ExtendAllocationRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_CORRECT", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (!alloc.getStatus().occupiesBed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only APPROVED, SCHEDULED, or ACTIVE allocations can be extended");
        }
        if (request.newPlannedEndDate().isBefore(alloc.getEffectiveStartDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Planned end date cannot precede start date");
        }
        BoardingCategory category = requireActiveCategory(orgId, branchId, alloc.getBoardingCategoryId());
        validateCategoryDates(category, alloc.getEffectiveStartDate(), request.newPlannedEndDate());
        ensureNoOverlap(orgId, alloc.getBedId(), alloc.getStudentProfileId(), alloc.getId(),
                alloc.getEffectiveStartDate(), request.newPlannedEndDate());

        LocalDate previousEnd = alloc.getPlannedEndDate();
        alloc.setPlannedEndDate(request.newPlannedEndDate());
        try {
            allocationRepository.saveAndFlush(alloc);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Extension conflicts with another allocation date range.");
        }
        recordHistory(alloc, BoardingAllocationHistoryAction.EXTENDED, alloc.getStatus(), alloc.getStatus(),
                alloc.getBedId(), alloc.getBedId(), request.newPlannedEndDate(), request.reason().trim(), actor.userId(),
                "previousPlannedEnd=" + previousEnd + "; newPlannedEnd=" + request.newPlannedEndDate());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_EXTENDED", "BOARDING_ALLOCATION", alloc.getId(),
                "previousEnd=" + previousEnd + "; newEnd=" + request.newPlannedEndDate());
        return toAllocationResponse(alloc);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse end(UUID orgId, UUID branchId, UUID allocationId, EndAllocationRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_END", null, null, false);
        BoardingAllocation alloc = lockAllocation(orgId, branchId, allocationId);
        if (!alloc.getStatus().occupiesBed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only occupying allocations can be ended");
        }
        if (request.actualEndDate().isBefore(alloc.getEffectiveStartDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Actual end date cannot precede start date");
        }
        BoardingAllocationStatus from = alloc.getStatus();
        alloc.setStatus(BoardingAllocationStatus.ENDED);
        alloc.setActualEndDate(request.actualEndDate());
        alloc.setEndReason(request.reason().trim());
        alloc.setEndedBy(actor.userId());
        alloc.setEndedAt(Instant.now());
        allocationRepository.saveAndFlush(alloc);

        HostelBed bed = lockBed(orgId, branchId, alloc.getBedId());
        bed.setStatus(BedStatus.AVAILABLE);
        bedRepository.saveAndFlush(bed);

        recordHistory(alloc, BoardingAllocationHistoryAction.ENDED, from, BoardingAllocationStatus.ENDED,
                bed.getId(), null, request.actualEndDate(), request.reason().trim(), actor.userId(), null);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_ENDED", "BOARDING_ALLOCATION", alloc.getId(),
                "bedId=" + bed.getId() + "; actualEnd=" + request.actualEndDate());
        enqueueEvent(alloc, "HOSTEL_ALLOCATION_ENDED", actor.userId(),
                "hostel-alloc-end-" + alloc.getId(),
                "{\"allocationId\":\"" + alloc.getId() + "\",\"actualEndDate\":\"" + request.actualEndDate() + "\"}");
        return toAllocationResponse(alloc);
    }

    /**
     * Atomic bed/room transfer: locks source and destination beds in deterministic UUID order,
     * ends the old allocation with status TRANSFERRED, releases the old bed, creates and activates
     * (or schedules) the new allocation on the destination bed, records append-only history on
     * BOTH allocations, and persists a {@link BoardingTransfer} record — all in one transaction.
     */
    @Transactional(transactionManager = "schoolTransactionManager")
    public TransferResponse transfer(
            UUID orgId, UUID branchId, UUID allocationId, TransferAllocationRequest request, String idempotencyKey) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ALLOCATION_TRANSFER", null, null, false);

        DomainIdempotencyService.ClaimResult claim = null;
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            String canonical = allocationId + "|" + request.targetBedId() + "|" + request.transferDate();
            claim = idempotencyService.claimOrReplay(
                    orgId, branchId, "HOSTEL", "ALLOCATION_TRANSFER", idempotencyKey, actor.userId(),
                    canonical, Duration.ofDays(7));
            if (claim.replay() && claim.operation().getResourceId() != null) {
                UUID existingTransferId = claim.operation().getResourceId();
                BoardingTransfer existing = transferRepository.findById(existingTransferId)
                        .filter(t -> orgId.equals(t.getOrganizationId()) && branchId.equals(t.getBranchId()))
                        .orElseThrow(() -> notFound("Transfer not found"));
                return toTransferResponse(existing);
            }
        }

        BoardingAllocation oldAlloc = lockAllocation(orgId, branchId, allocationId);
        if (!oldAlloc.getStatus().occupiesBed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only APPROVED, SCHEDULED, or ACTIVE allocations can be transferred");
        }
        if (oldAlloc.getBedId().equals(request.targetBedId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target bed must differ from the current bed");
        }
        if (request.transferDate().isBefore(oldAlloc.getEffectiveStartDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Transfer date cannot precede allocation start date");
        }

        // Deterministic lock order prevents deadlocks under concurrent cross-transfers (A->B and B->A).
        UUID firstBedId = oldAlloc.getBedId().compareTo(request.targetBedId()) < 0
                ? oldAlloc.getBedId() : request.targetBedId();
        UUID secondBedId = firstBedId.equals(oldAlloc.getBedId())
                ? request.targetBedId() : oldAlloc.getBedId();
        HostelBed firstBed = lockBed(orgId, branchId, firstBedId);
        HostelBed secondBed = lockBed(orgId, branchId, secondBedId);
        HostelBed oldBed = oldAlloc.getBedId().equals(firstBedId) ? firstBed : secondBed;
        HostelBed targetBed = request.targetBedId().equals(firstBedId) ? firstBed : secondBed;

        HostelRoom targetRoom = requireUsableBedAndRoom(orgId, branchId, targetBed, null);
        LocalDate end = oldAlloc.getPlannedEndDate() == null ? OPEN_END : oldAlloc.getPlannedEndDate();
        if (oldAlloc.getPlannedEndDate() != null && request.transferDate().isAfter(oldAlloc.getPlannedEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Transfer date cannot be after the allocation's planned end date");
        }
        ensureNoOverlap(orgId, targetBed.getId(), oldAlloc.getStudentProfileId(), oldAlloc.getId(),
                request.transferDate(), end);

        BoardingAllocationStatus oldFrom = oldAlloc.getStatus();
        oldAlloc.setStatus(BoardingAllocationStatus.TRANSFERRED);
        oldAlloc.setActualEndDate(request.transferDate());
        oldAlloc.setEndReason(request.reason().trim());
        oldAlloc.setEndedBy(actor.userId());
        oldAlloc.setEndedAt(Instant.now());
        // Flush first so PostgreSQL btree_gist exclusion constraints see the old range vacated.
        allocationRepository.saveAndFlush(oldAlloc);

        oldBed.setStatus(BedStatus.AVAILABLE);
        bedRepository.saveAndFlush(oldBed);

        boolean activeNow = !request.transferDate().isAfter(LocalDate.now());
        BoardingAllocationStatus newStatus = activeNow
                ? BoardingAllocationStatus.ACTIVE : BoardingAllocationStatus.SCHEDULED;

        BoardingAllocation newAlloc;
        try {
            newAlloc = allocationRepository.saveAndFlush(BoardingAllocation.builder()
                    .organizationId(orgId)
                    .branchId(branchId)
                    .studentProfileId(oldAlloc.getStudentProfileId())
                    .boardingCategoryId(oldAlloc.getBoardingCategoryId())
                    .buildingId(targetRoom.getBuildingId())
                    .roomId(targetRoom.getId())
                    .bedId(targetBed.getId())
                    .academicSessionId(oldAlloc.getAcademicSessionId())
                    .termId(oldAlloc.getTermId())
                    .effectiveStartDate(request.transferDate())
                    .plannedEndDate(oldAlloc.getPlannedEndDate())
                    .status(newStatus)
                    .guardianAuthRequired(Boolean.TRUE.equals(oldAlloc.getGuardianAuthRequired()))
                    .guardianAuthorisedByName(oldAlloc.getGuardianAuthorisedByName())
                    .guardianAuthorisedAt(oldAlloc.getGuardianAuthorisedAt())
                    .guardianAuthNote(oldAlloc.getGuardianAuthNote())
                    .requestedBy(actor.userId())
                    .approvedBy(actor.userId())
                    .approvedAt(Instant.now())
                    .reason(request.reason().trim())
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Transfer conflict: target bed or student already has an overlapping allocation.");
        }

        targetBed.setStatus(activeNow ? BedStatus.OCCUPIED : BedStatus.RESERVED);
        bedRepository.saveAndFlush(targetBed);

        BoardingTransfer transfer = transferRepository.saveAndFlush(BoardingTransfer.builder()
                .organizationId(orgId)
                .branchId(branchId)
                .studentProfileId(oldAlloc.getStudentProfileId())
                .fromAllocationId(oldAlloc.getId())
                .toAllocationId(newAlloc.getId())
                .fromBedId(oldBed.getId())
                .toBedId(targetBed.getId())
                .transferDate(request.transferDate())
                .reason(request.reason().trim())
                .transferredBy(actor.userId())
                .build());

        recordHistory(oldAlloc, BoardingAllocationHistoryAction.TRANSFERRED_OUT, oldFrom, BoardingAllocationStatus.TRANSFERRED,
                oldBed.getId(), targetBed.getId(), request.transferDate(), request.reason().trim(), actor.userId(),
                "transferId=" + transfer.getId() + "; toAllocationId=" + newAlloc.getId());
        recordHistory(newAlloc, BoardingAllocationHistoryAction.TRANSFERRED_IN, null, newStatus,
                oldBed.getId(), targetBed.getId(), request.transferDate(), request.reason().trim(), actor.userId(),
                "transferId=" + transfer.getId() + "; fromAllocationId=" + oldAlloc.getId());

        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "BOARDING_ALLOCATION_TRANSFERRED", "BOARDING_TRANSFER", transfer.getId(),
                "fromBed=" + oldBed.getId() + "; toBed=" + targetBed.getId() + "; date=" + request.transferDate());
        enqueueEvent(newAlloc, "HOSTEL_ALLOCATION_TRANSFERRED", actor.userId(),
                "hostel-transfer-" + transfer.getId(),
                "{\"transferId\":\"" + transfer.getId() + "\",\"fromAllocationId\":\"" + oldAlloc.getId()
                        + "\",\"toAllocationId\":\"" + newAlloc.getId() + "\"}");

        if (claim != null) {
            idempotencyService.complete(claim.operation().getId(), 201,
                    "{\"transferId\":\"" + transfer.getId() + "\"}", transfer.getId());
        }
        return toTransferResponse(transfer);
    }

    // ---------------- Helpers ----------------

    private HostelRoom requireUsableBedAndRoom(UUID orgId, UUID branchId, HostelBed bed, UUID excludeAllocationId) {
        if (bed.getStatus() == BedStatus.MAINTENANCE || bed.getStatus() == BedStatus.OUT_OF_SERVICE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Bed is under " + bed.getStatus() + " and cannot be allocated");
        }
        HostelRoom room = roomRepository.findByIdAndOrganizationIdAndBranchId(bed.getRoomId(), orgId, branchId)
                .orElseThrow(() -> notFound("Hostel room not found"));
        if (room.getOperationalStatus() != RoomOperationalStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Room is " + room.getOperationalStatus() + " and cannot accept allocations");
        }
        if (excludeAllocationId == null && (bed.getStatus() == BedStatus.OCCUPIED || bed.getStatus() == BedStatus.RESERVED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bed is already " + bed.getStatus());
        }
        return room;
    }

    private void ensureNoOverlap(UUID orgId, UUID bedId, UUID studentId, UUID excludeId,
                                 LocalDate startDate, LocalDate endDate) {
        if (allocationRepository.existsOverlappingBedAllocation(
                orgId, bedId, OCCUPYING_STATUSES, excludeId, startDate, endDate, OPEN_END)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This bed already has an overlapping active or scheduled allocation");
        }
        if (allocationRepository.existsOverlappingStudentAllocation(
                orgId, studentId, OCCUPYING_STATUSES, excludeId, startDate, endDate, OPEN_END)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This student already has an overlapping active or scheduled boarding allocation");
        }
    }

    private void validateCategoryDates(BoardingCategory category, LocalDate start, LocalDate plannedEnd) {
        if (plannedEnd != null && start.isAfter(plannedEnd)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date cannot be after planned end date");
        }
        if (Boolean.TRUE.equals(category.getRequiresPlannedEndDate()) && plannedEnd == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A planned end date is required for boarding category " + category.getName());
        }
        if (category.getMaxDurationDays() != null && plannedEnd != null) {
            long days = ChronoUnit.DAYS.between(start, plannedEnd);
            if (days > category.getMaxDurationDays()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Duration exceeds maximum " + category.getMaxDurationDays() + " days for " + category.getName());
            }
        }
    }

    private void validateAcademicLinks(UUID orgId, UUID sessionId, UUID termId) {
        if (sessionId != null && sessionRepository.findByIdAndOrganizationId(sessionId, orgId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Academic session not found in organisation");
        }
        if (termId != null && termRepository.findByIdAndOrganizationId(termId, orgId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Academic term not found in organisation");
        }
    }

    private BoardingCategory requireActiveCategory(UUID orgId, UUID branchId, UUID id) {
        return categoryRepository.findByIdAndOrganizationId(id, orgId)
                .filter(c -> Boolean.TRUE.equals(c.getActive()))
                .filter(c -> c.getBranchId() == null || branchId.equals(c.getBranchId()))
                .orElseThrow(() -> notFound("Active boarding category not found for this branch"));
    }

    private HostelBed lockBed(UUID orgId, UUID branchId, UUID bedId) {
        return bedRepository.findByIdForUpdate(bedId, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel bed not found in this branch"));
    }

    private BoardingAllocation lockAllocation(UUID orgId, UUID branchId, UUID allocationId) {
        return allocationRepository.findByIdForUpdate(allocationId, orgId, branchId)
                .orElseThrow(() -> notFound("Boarding allocation not found in this branch"));
    }

    private BoardingAllocation requireAllocation(UUID orgId, UUID branchId, UUID allocationId) {
        return allocationRepository.findByIdAndOrganizationIdAndBranchId(allocationId, orgId, branchId)
                .orElseThrow(() -> notFound("Boarding allocation not found in this branch"));
    }

    private void recordHistory(BoardingAllocation alloc, BoardingAllocationHistoryAction action,
                               BoardingAllocationStatus from, BoardingAllocationStatus to,
                               UUID fromBed, UUID toBed, LocalDate effectiveDate,
                               String reason, UUID actorId, String details) {
        historyRepository.saveAndFlush(BoardingAllocationHistory.builder()
                .organizationId(alloc.getOrganizationId())
                .branchId(alloc.getBranchId())
                .allocationId(alloc.getId())
                .studentProfileId(alloc.getStudentProfileId())
                .action(action)
                .fromStatus(from)
                .toStatus(to)
                .fromBedId(fromBed)
                .toBedId(toBed)
                .effectiveDate(effectiveDate)
                .reason(reason)
                .actorUserId(actorId)
                .details(details)
                .build());
    }

    private void enqueueEvent(BoardingAllocation alloc, String eventType, UUID actorId, String key, String payload) {
        outboxService.enqueue(new DomainEventOutboxService.EventEnvelope(
                alloc.getOrganizationId(), alloc.getBranchId(), "HOSTEL", eventType, 1,
                "BOARDING_ALLOCATION", alloc.getId(), actorId, DomainEventOutbox.ActorSource.USER,
                key, key, Instant.now(), payload
        ));
    }

    private BoardingCategoryResponse toCategoryResponse(BoardingCategory c) {
        return new BoardingCategoryResponse(
                c.getId(), c.getBranchId(), c.getCode(), c.getName(), c.getCategoryType(),
                c.getDescription(), Boolean.TRUE.equals(c.getRequiresGuardianAuthorisation()),
                Boolean.TRUE.equals(c.getRequiresPlannedEndDate()), c.getMaxDurationDays(),
                Boolean.TRUE.equals(c.getActive()));
    }

    private AllocationResponse toAllocationResponse(BoardingAllocation a) {
        StudentProfile student = studentRepository.findByIdAndBranchIdAndOrganizationId(
                a.getStudentProfileId(), a.getBranchId(), a.getOrganizationId()).orElse(null);
        BoardingCategory category = categoryRepository.findByIdAndOrganizationId(
                a.getBoardingCategoryId(), a.getOrganizationId()).orElse(null);
        HostelBuilding building = buildingRepository.findByIdAndOrganizationIdAndBranchId(
                a.getBuildingId(), a.getOrganizationId(), a.getBranchId()).orElse(null);
        HostelRoom room = roomRepository.findByIdAndOrganizationIdAndBranchId(
                a.getRoomId(), a.getOrganizationId(), a.getBranchId()).orElse(null);
        HostelBed bed = bedRepository.findByIdAndOrganizationIdAndBranchId(
                a.getBedId(), a.getOrganizationId(), a.getBranchId()).orElse(null);
        return new AllocationResponse(
                a.getId(), a.getBranchId(), a.getStudentProfileId(),
                student == null ? "Unknown student" : (student.getFirstName() + " " + student.getLastName()).trim(),
                student == null ? null : student.getAdmissionNumber(),
                a.getBoardingCategoryId(),
                category == null ? null : category.getName(),
                category == null ? null : category.getCategoryType(),
                a.getBuildingId(), building == null ? null : building.getName(),
                a.getRoomId(), room == null ? null : room.getRoomNumber(),
                a.getBedId(), bed == null ? null : bed.getBedCode(),
                a.getAcademicSessionId(), a.getTermId(),
                a.getEffectiveStartDate(), a.getPlannedEndDate(), a.getActualEndDate(),
                a.getStatus(),
                Boolean.TRUE.equals(a.getGuardianAuthRequired()),
                a.getGuardianAuthorisedByName(), a.getGuardianAuthorisedAt(),
                a.getRequestedBy(), a.getApprovedBy(), a.getApprovedAt(),
                a.getEndedBy(), a.getEndedAt(), a.getReason(), a.getEndReason(),
                a.getCreatedAt(), a.getUpdatedAt()
        );
    }

    private TransferResponse toTransferResponse(BoardingTransfer t) {
        return new TransferResponse(
                t.getId(), t.getStudentProfileId(), t.getFromAllocationId(), t.getToAllocationId(),
                t.getFromBedId(), t.getToBedId(), t.getTransferDate(), t.getReason(),
                t.getTransferredBy(), t.getCreatedAt());
    }

    private static String cleanOptional(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private static ResponseStatusException notFound(String msg) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, msg);
    }
}
