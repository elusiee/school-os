package com.empuci.school_mgt_system.modules.hostel.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutbox;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelOperationsDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * H3 — Residential presence roll calls and leave/exeat request/review/approval lifecycle.
 *
 * <p>Important architectural boundary (D8 pending): approval of leave/exeat NEVER records
 * actual departure or return and NEVER modifies Gate state. Leave status is capped at
 * {@code APPROVED}/{@code REJECTED}/{@code CANCELLED} until the Gate linkage contract is approved.</p>
 */
@Service
@RequiredArgsConstructor
public class HostelRollCallAndLeaveService {

    private final OperationalAccessEvaluator accessEvaluator;
    private final HostelBuildingRepository buildingRepository;
    private final BoardingAllocationRepository allocationRepository;
    private final HostelRollCallSessionRepository sessionRepository;
    private final HostelRollCallEntryRepository entryRepository;
    private final HostelRollCallEntryHistoryRepository entryHistoryRepository;
    private final HostelLeaveRequestRepository leaveRepository;
    private final HostelLeaveHistoryRepository leaveHistoryRepository;
    private final AuditService auditService;
    private final DomainEventOutboxService outboxService;

    // ---------------- Roll Call ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RollCallSessionResponse> listSessions(UUID orgId, UUID branchId, LocalDate date) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_ROLL_CALL_VIEW");
        List<HostelRollCallSession> rows = date == null
                ? sessionRepository.findByOrganizationIdAndBranchIdOrderBySessionDateDescCreatedAtDesc(orgId, branchId)
                : sessionRepository.findByOrganizationIdAndBranchIdAndSessionDateOrderByCreatedAtDesc(orgId, branchId, date);
        return rows.stream().map(this::toSessionResponse).toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RollCallEntryResponse> listEntries(UUID orgId, UUID branchId, UUID sessionId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_ROLL_CALL_VIEW");
        requireSession(orgId, branchId, sessionId);
        return entryRepository.findByOrganizationIdAndBranchIdAndSessionIdOrderByCreatedAtAsc(orgId, branchId, sessionId)
                .stream().map(this::toEntryResponse).toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RollCallHistoryResponse> entryHistory(UUID orgId, UUID branchId, UUID entryId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_ROLL_CALL_VIEW");
        requireEntry(orgId, branchId, entryId);
        return entryHistoryRepository.findByOrganizationIdAndBranchIdAndEntryIdOrderByCreatedAtDesc(orgId, branchId, entryId)
                .stream().map(h -> new RollCallHistoryResponse(
                        h.getId(), h.getEntryId(), h.getAction(), h.getFromStatus(), h.getToStatus(),
                        h.getReason(), h.getActorUserId(), h.getCreatedAt())).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RollCallSessionResponse openSession(UUID orgId, UUID branchId, OpenRollCallRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ROLL_CALL_RECORD",
                ResourceType.HOSTEL_BUILDING, request.buildingId(), false);
        buildingRepository.findByIdAndOrganizationIdAndBranchId(request.buildingId(), orgId, branchId)
                .orElseThrow(() -> notFound("Hostel building not found in this branch"));
        if (request.scheduledStart() != null && request.scheduledEnd() != null
                && !request.scheduledStart().isBefore(request.scheduledEnd())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Scheduled start must precede scheduled end");
        }

        HostelRollCallSession session;
        try {
            session = sessionRepository.saveAndFlush(HostelRollCallSession.builder()
                    .organizationId(orgId).branchId(branchId).buildingId(request.buildingId())
                    .sessionType(request.sessionType()).sessionDate(request.sessionDate())
                    .scheduledStart(request.scheduledStart()).scheduledEnd(request.scheduledEnd())
                    .status(HostelRollCallSession.Status.OPEN)
                    .openedBy(actor.userId()).openedAt(Instant.now())
                    .notes(cleanOptional(request.notes())).build());
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A roll-call session already exists for this building, type, date and start time");
        }

        // Initialise expected entries from ACTIVE allocations in the building.
        Instant dayStart = request.sessionDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant dayEnd = request.sessionDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        List<BoardingAllocation> active = allocationRepository
                .findByOrganizationIdAndBranchIdAndStatusOrderByCreatedAtDesc(
                        orgId, branchId, BoardingAllocationStatus.ACTIVE)
                .stream()
                .filter(a -> request.buildingId().equals(a.getBuildingId()))
                .toList();

        for (BoardingAllocation alloc : active) {
            boolean approvedLeave = leaveRepository.hasApprovedLeaveOverlapping(
                    orgId, branchId, alloc.getStudentProfileId(), dayStart, dayEnd);
            HostelRollCallEntry.EntryStatus initial = approvedLeave
                    ? HostelRollCallEntry.EntryStatus.APPROVED_LEAVE
                    : HostelRollCallEntry.EntryStatus.EXPECTED;
            HostelRollCallEntry entry = entryRepository.saveAndFlush(HostelRollCallEntry.builder()
                    .organizationId(orgId).branchId(branchId)
                    .sessionId(session.getId())
                    .studentProfileId(alloc.getStudentProfileId())
                    .allocationId(alloc.getId())
                    .status(initial).build());
            entryHistoryRepository.saveAndFlush(HostelRollCallEntryHistory.builder()
                    .organizationId(orgId).branchId(branchId)
                    .entryId(entry.getId()).sessionId(session.getId())
                    .studentProfileId(alloc.getStudentProfileId())
                    .action(HostelRollCallEntryHistory.Action.INITIALISED)
                    .fromStatus(null).toStatus(initial)
                    .reason(approvedLeave ? "Approved leave overlaps session date (approval is not proof of departure)" : null)
                    .actorUserId(actor.userId()).build());
        }

        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_ROLL_CALL_OPENED", "HOSTEL_ROLL_CALL_SESSION", session.getId(),
                "buildingId=" + request.buildingId() + "; type=" + request.sessionType()
                        + "; date=" + request.sessionDate() + "; expected=" + active.size());
        return toSessionResponse(session);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RollCallEntryResponse recordEntry(
            UUID orgId, UUID branchId, UUID sessionId, UUID studentId, RecordRollCallEntryRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ROLL_CALL_RECORD", null, null, false);
        HostelRollCallSession session = requireSession(orgId, branchId, sessionId);
        if (session.getStatus() == HostelRollCallSession.Status.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Session is CLOSED. Use the audited correction workflow.");
        }
        HostelRollCallEntry entry = entryRepository
                .findByOrganizationIdAndBranchIdAndSessionIdAndStudentProfileId(orgId, branchId, sessionId, studentId)
                .orElseThrow(() -> notFound("Student is not on this roll-call session roster"));
        if (entry.getStatus() == request.status()) {
            return toEntryResponse(entry);
        }
        HostelRollCallEntry.EntryStatus from = entry.getStatus();
        entry.setStatus(request.status());
        entry.setRecordedBy(actor.userId());
        entry.setRecordedAt(Instant.now());
        entry.setNotes(cleanOptional(request.notes()));
        entryRepository.saveAndFlush(entry);

        entryHistoryRepository.saveAndFlush(HostelRollCallEntryHistory.builder()
                .organizationId(orgId).branchId(branchId)
                .entryId(entry.getId()).sessionId(sessionId)
                .studentProfileId(studentId)
                .action(HostelRollCallEntryHistory.Action.RECORDED)
                .fromStatus(from).toStatus(request.status())
                .reason(cleanOptional(request.notes()))
                .actorUserId(actor.userId()).build());
        return toEntryResponse(entry);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RollCallEntryResponse correctEntry(
            UUID orgId, UUID branchId, UUID entryId, CorrectRollCallEntryRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ROLL_CALL_CORRECT", null, null, false);
        HostelRollCallEntry entry = requireEntry(orgId, branchId, entryId);
        HostelRollCallEntry.EntryStatus from = entry.getStatus();
        entry.setStatus(request.status());
        entry.setRecordedBy(actor.userId());
        entry.setRecordedAt(Instant.now());
        entry.setNotes(request.reason().trim());
        entryRepository.saveAndFlush(entry);

        entryHistoryRepository.saveAndFlush(HostelRollCallEntryHistory.builder()
                .organizationId(orgId).branchId(branchId)
                .entryId(entry.getId()).sessionId(entry.getSessionId())
                .studentProfileId(entry.getStudentProfileId())
                .action(HostelRollCallEntryHistory.Action.CORRECTED)
                .fromStatus(from).toStatus(request.status())
                .reason(request.reason().trim())
                .actorUserId(actor.userId()).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_ROLL_CALL_CORRECTED", "HOSTEL_ROLL_CALL_ENTRY", entry.getId(),
                "from=" + from + "; to=" + request.status());
        return toEntryResponse(entry);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RollCallSessionResponse closeSession(UUID orgId, UUID branchId, UUID sessionId) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_ROLL_CALL_CLOSE", null, null, false);
        HostelRollCallSession session = requireSession(orgId, branchId, sessionId);
        if (session.getStatus() == HostelRollCallSession.Status.CLOSED) {
            return toSessionResponse(session);
        }
        long unaccounted = entryRepository
                .findByOrganizationIdAndBranchIdAndSessionIdOrderByCreatedAtAsc(orgId, branchId, sessionId)
                .stream()
                .filter(e -> e.getStatus() == HostelRollCallEntry.EntryStatus.EXPECTED
                        || e.getStatus() == HostelRollCallEntry.EntryStatus.ABSENT
                        || e.getStatus() == HostelRollCallEntry.EntryStatus.PENDING_VERIFICATION)
                .count();
        session.setStatus(HostelRollCallSession.Status.CLOSED);
        session.setClosedBy(actor.userId());
        session.setClosedAt(Instant.now());
        sessionRepository.saveAndFlush(session);

        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_ROLL_CALL_CLOSED", "HOSTEL_ROLL_CALL_SESSION", session.getId(),
                "unresolvedOrAbsentCount=" + unaccounted);
        outboxService.enqueue(new DomainEventOutboxService.EventEnvelope(
                orgId, branchId, "HOSTEL", "HOSTEL_ROLL_CALL_CLOSED", 1,
                "HOSTEL_ROLL_CALL_SESSION", session.getId(), actor.userId(),
                DomainEventOutbox.ActorSource.USER, "hostel-rc-close-" + session.getId(),
                "hostel-rc-close-" + session.getId(), Instant.now(),
                "{\"sessionId\":\"" + session.getId() + "\",\"unresolvedCount\":" + unaccounted + "}"));
        return toSessionResponse(session);
    }

    // ---------------- Leave / Exeat (approval ONLY; D8 gates departure/return) ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<LeaveResponse> listLeaves(UUID orgId, UUID branchId, HostelLeaveRequest.Status status) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_LEAVE_VIEW");
        List<HostelLeaveRequest> rows = status == null
                ? leaveRepository.findByOrganizationIdAndBranchIdOrderByExpectedDepartureAtDesc(orgId, branchId)
                : leaveRepository.findByOrganizationIdAndBranchIdAndStatusOrderByExpectedDepartureAtDesc(orgId, branchId, status);
        return rows.stream().map(this::toLeaveResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public LeaveResponse createLeave(UUID orgId, UUID branchId, CreateLeaveRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_LEAVE_CREATE", null, null, false);
        if (!request.expectedDepartureAt().isBefore(request.expectedReturnAt())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected departure must precede expected return");
        }
        BoardingAllocation alloc = allocationRepository
                .findByIdAndOrganizationIdAndBranchId(request.allocationId(), orgId, branchId)
                .filter(a -> a.getStudentProfileId().equals(request.studentProfileId()))
                .filter(a -> a.getStatus() == BoardingAllocationStatus.ACTIVE
                        || a.getStatus() == BoardingAllocationStatus.SCHEDULED)
                .orElseThrow(() -> notFound("Active or scheduled boarding allocation not found for student"));

        boolean guardianReq = request.guardianAuthRequired() == null ? true : request.guardianAuthRequired();
        HostelLeaveRequest.Status status = Boolean.TRUE.equals(request.submitImmediately())
                ? (guardianReq ? HostelLeaveRequest.Status.PENDING_GUARDIAN_AUTH : HostelLeaveRequest.Status.PENDING_REVIEW)
                : HostelLeaveRequest.Status.DRAFT;

        HostelLeaveRequest saved = leaveRepository.saveAndFlush(HostelLeaveRequest.builder()
                .organizationId(orgId).branchId(branchId)
                .studentProfileId(request.studentProfileId()).allocationId(alloc.getId())
                .leaveType(request.leaveType()).reason(request.reason().trim())
                .destination(cleanOptional(request.destination()))
                .contactPhone(cleanOptional(request.contactPhone()))
                .expectedDepartureAt(request.expectedDepartureAt())
                .expectedReturnAt(request.expectedReturnAt())
                .status(status).guardianAuthRequired(guardianReq)
                .requestedBy(actor.userId()).build());
        recordLeaveHistory(saved, "CREATED", null, status, null, actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_LEAVE_CREATED", "HOSTEL_LEAVE_REQUEST", saved.getId(),
                "type=" + request.leaveType() + "; status=" + status);
        return toLeaveResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public LeaveResponse guardianAuthoriseLeave(UUID orgId, UUID branchId, UUID leaveId, LeaveGuardianAuthRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_LEAVE_REVIEW", null, null, false);
        HostelLeaveRequest leave = requireLeave(orgId, branchId, leaveId);
        if (leave.getStatus() != HostelLeaveRequest.Status.PENDING_GUARDIAN_AUTH
                && leave.getStatus() != HostelLeaveRequest.Status.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot record guardian authorisation in status " + leave.getStatus());
        }
        HostelLeaveRequest.Status from = leave.getStatus();
        leave.setGuardianAuthorisedByName(request.authorisedByName().trim());
        leave.setGuardianAuthorisedAt(Instant.now());
        leave.setGuardianAuthNote(cleanOptional(request.note()));
        leave.setStatus(HostelLeaveRequest.Status.PENDING_REVIEW);
        leaveRepository.saveAndFlush(leave);
        recordLeaveHistory(leave, "GUARDIAN_AUTHORISED", from, leave.getStatus(), cleanOptional(request.note()), actor.userId());
        return toLeaveResponse(leave);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public LeaveResponse reviewLeave(UUID orgId, UUID branchId, UUID leaveId, LeaveDecisionRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_LEAVE_REVIEW", null, null, false);
        HostelLeaveRequest leave = requireLeave(orgId, branchId, leaveId);
        if (leave.getStatus() != HostelLeaveRequest.Status.PENDING_REVIEW) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Leave request must be PENDING_REVIEW");
        }
        HostelLeaveRequest.Status from = leave.getStatus();
        leave.setReviewedBy(actor.userId());
        leave.setReviewedAt(Instant.now());
        leave.setDecisionNote(request == null ? null : cleanOptional(request.note()));
        leave.setStatus(HostelLeaveRequest.Status.PENDING_APPROVAL);
        leaveRepository.saveAndFlush(leave);
        recordLeaveHistory(leave, "REVIEWED", from, leave.getStatus(), leave.getDecisionNote(), actor.userId());
        return toLeaveResponse(leave);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public LeaveResponse approveLeave(UUID orgId, UUID branchId, UUID leaveId, LeaveDecisionRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_LEAVE_APPROVE", null, null, false);
        HostelLeaveRequest leave = requireLeave(orgId, branchId, leaveId);
        if (leave.getStatus() != HostelLeaveRequest.Status.PENDING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Leave request must be PENDING_APPROVAL");
        }
        if (Boolean.TRUE.equals(leave.getGuardianAuthRequired()) && leave.getGuardianAuthorisedAt() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Guardian authorisation is required before approval");
        }
        HostelLeaveRequest.Status from = leave.getStatus();
        leave.setApprovedBy(actor.userId());
        leave.setApprovedAt(Instant.now());
        leave.setDecisionNote(request == null ? null : cleanOptional(request.note()));
        // Approval permits leave — it NEVER marks the student as departed (D8).
        leave.setStatus(HostelLeaveRequest.Status.APPROVED);
        leaveRepository.saveAndFlush(leave);
        recordLeaveHistory(leave, "APPROVED", from, leave.getStatus(), leave.getDecisionNote(), actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_LEAVE_APPROVED", "HOSTEL_LEAVE_REQUEST", leave.getId(),
                "note=approval_does_not_record_departure");
        outboxService.enqueue(new DomainEventOutboxService.EventEnvelope(
                orgId, branchId, "HOSTEL", "HOSTEL_LEAVE_APPROVED", 1,
                "HOSTEL_LEAVE_REQUEST", leave.getId(), actor.userId(),
                DomainEventOutbox.ActorSource.USER, "hostel-leave-approve-" + leave.getId(),
                "hostel-leave-approve-" + leave.getId(), Instant.now(),
                "{\"leaveRequestId\":\"" + leave.getId() + "\",\"departed\":false}"));
        return toLeaveResponse(leave);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public LeaveResponse rejectLeave(UUID orgId, UUID branchId, UUID leaveId, LeaveDecisionRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_LEAVE_APPROVE", null, null, false);
        HostelLeaveRequest leave = requireLeave(orgId, branchId, leaveId);
        if (leave.getStatus() == HostelLeaveRequest.Status.APPROVED
                || leave.getStatus() == HostelLeaveRequest.Status.REJECTED
                || leave.getStatus() == HostelLeaveRequest.Status.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Leave request cannot be rejected from " + leave.getStatus());
        }
        HostelLeaveRequest.Status from = leave.getStatus();
        leave.setStatus(HostelLeaveRequest.Status.REJECTED);
        leave.setDecisionNote(request == null ? null : cleanOptional(request.note()));
        leaveRepository.saveAndFlush(leave);
        recordLeaveHistory(leave, "REJECTED", from, leave.getStatus(), leave.getDecisionNote(), actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_LEAVE_REJECTED", "HOSTEL_LEAVE_REQUEST", leave.getId(), null);
        return toLeaveResponse(leave);
    }

    private HostelRollCallSession requireSession(UUID orgId, UUID branchId, UUID id) {
        return sessionRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Roll-call session not found in this branch"));
    }

    private HostelRollCallEntry requireEntry(UUID orgId, UUID branchId, UUID id) {
        return entryRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Roll-call entry not found in this branch"));
    }

    private HostelLeaveRequest requireLeave(UUID orgId, UUID branchId, UUID id) {
        return leaveRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Leave request not found in this branch"));
    }

    private void recordLeaveHistory(HostelLeaveRequest l, String action,
                                    HostelLeaveRequest.Status from, HostelLeaveRequest.Status to,
                                    String reason, UUID actorId) {
        leaveHistoryRepository.saveAndFlush(HostelLeaveHistory.builder()
                .organizationId(l.getOrganizationId()).branchId(l.getBranchId())
                .leaveRequestId(l.getId()).studentProfileId(l.getStudentProfileId())
                .action(action).fromStatus(from == null ? null : from.name()).toStatus(to.name())
                .reason(reason).actorUserId(actorId).build());
    }

    private RollCallSessionResponse toSessionResponse(HostelRollCallSession s) {
        return new RollCallSessionResponse(s.getId(), s.getBuildingId(), s.getSessionType(),
                s.getSessionDate(), s.getScheduledStart(), s.getScheduledEnd(), s.getStatus(),
                s.getOpenedBy(), s.getOpenedAt(), s.getClosedBy(), s.getClosedAt(), s.getNotes());
    }

    private RollCallEntryResponse toEntryResponse(HostelRollCallEntry e) {
        return new RollCallEntryResponse(e.getId(), e.getSessionId(), e.getStudentProfileId(),
                e.getAllocationId(), e.getStatus(), e.getRecordedBy(), e.getRecordedAt(), e.getNotes());
    }

    private LeaveResponse toLeaveResponse(HostelLeaveRequest l) {
        return new LeaveResponse(l.getId(), l.getStudentProfileId(), l.getAllocationId(),
                l.getLeaveType(), l.getReason(), l.getDestination(), l.getContactPhone(),
                l.getExpectedDepartureAt(), l.getExpectedReturnAt(), l.getStatus(),
                Boolean.TRUE.equals(l.getGuardianAuthRequired()), l.getGuardianAuthorisedByName(),
                l.getGuardianAuthorisedAt(), l.getRequestedBy(), l.getReviewedBy(), l.getReviewedAt(),
                l.getApprovedBy(), l.getApprovedAt(), l.getDecisionNote(),
                true, l.getCreatedAt(), l.getUpdatedAt());
    }

    private static String cleanOptional(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private static ResponseStatusException notFound(String m) { return new ResponseStatusException(HttpStatus.NOT_FOUND, m); }
}
