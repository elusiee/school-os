package com.empuci.school_mgt_system.modules.hostel.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleActivationService;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutbox;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Phase G — Linked-child Parent Portal Hostel summary & leave-request service.
 *
 * <p>Security boundaries:
 * <ul>
 *   <li>Every call verifies {@link ParentStudentMappingRepository} for (parent, student, org).</li>
 *   <li>NEVER exposes roommate info, welfare/safeguarding cases, dietary details, or internal staff notes.</li>
 *   <li>Leave requests ALWAYS enter {@code PENDING_REVIEW} (never {@code APPROVED} or {@code DEPARTED} — D8 pending).</li>
 * </ul></p>
 */
@Service
@RequiredArgsConstructor
public class ParentHostelService {

    public record ParentBoardingAllocationView(
            UUID id,
            String buildingName,
            String roomNumber,
            String bedLabel,
            BoardingAllocationStatus status,
            LocalDate effectiveStartDate,
            LocalDate plannedEndDate
    ) {}

    public record ParentLeaveRequestView(
            UUID id,
            HostelLeaveRequest.LeaveType leaveType,
            Instant expectedDepartureAt,
            Instant expectedReturnAt,
            HostelLeaveRequest.Status status,
            boolean gateDepartureDeferredPendingD8,
            Instant createdAt
    ) {}

    public record ParentHostelSummary(
            UUID studentProfileId,
            List<ParentBoardingAllocationView> allocations,
            List<ParentLeaveRequestView> leaveRequests
    ) {}

    public record CreateParentLeaveRequest(
            @NotNull UUID allocationId,
            @NotNull HostelLeaveRequest.LeaveType leaveType,
            @NotBlank String reason,
            String destination,
            String contactPhone,
            @NotNull Instant expectedDepartureAt,
            @NotNull Instant expectedReturnAt
    ) {}

    private final OperationalAccessEvaluator accessEvaluator;
    private final ModuleActivationService moduleActivationService;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final StudentProfileRepository studentRepository;
    private final BoardingAllocationRepository allocationRepository;
    private final HostelBuildingRepository buildingRepository;
    private final HostelRoomRepository roomRepository;
    private final HostelBedRepository bedRepository;
    private final HostelLeaveRequestRepository leaveRepository;
    private final HostelLeaveHistoryRepository leaveHistoryRepository;
    private final DomainEventOutboxService outboxService;
    private final AuditService auditService;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public ParentHostelSummary getChildHostelSummary(UUID orgId, UUID studentId) {
        AuthenticatedUser actor = requireLinkedParent(orgId, studentId);
        List<ParentBoardingAllocationView> allocations = allocationRepository
                .findByOrganizationIdAndStudentProfileIdOrderByEffectiveStartDateDesc(orgId, studentId)
                .stream().map(a -> {
                    String buildingName = buildingRepository
                            .findByIdAndOrganizationIdAndBranchId(a.getBuildingId(), orgId, a.getBranchId())
                            .map(HostelBuilding::getName).orElse("Hostel");
                    String roomNumber = roomRepository
                            .findByIdAndOrganizationIdAndBranchId(a.getRoomId(), orgId, a.getBranchId())
                            .map(HostelRoom::getRoomNumber).orElse("");
                    String bedLabel = bedRepository
                            .findByIdAndOrganizationIdAndBranchId(a.getBedId(), orgId, a.getBranchId())
                            .map(b -> b.getBedLabel() != null ? b.getBedLabel() : b.getBedCode()).orElse("");
                    return new ParentBoardingAllocationView(
                            a.getId(), buildingName, roomNumber, bedLabel,
                            a.getStatus(), a.getEffectiveStartDate(), a.getPlannedEndDate());
                }).toList();

        List<ParentLeaveRequestView> leaves = leaveRepository
                .findByOrganizationIdAndStudentProfileIdOrderByExpectedDepartureAtDesc(orgId, studentId)
                .stream().map(l -> new ParentLeaveRequestView(
                        l.getId(), l.getLeaveType(), l.getExpectedDepartureAt(),
                        l.getExpectedReturnAt(), l.getStatus(), true, l.getCreatedAt())).toList();

        auditService.recordForOrganization(orgId, null, actor.userId(),
                "PARENT_HOSTEL_SUMMARY_VIEWED", "STUDENT", studentId, "records=" + allocations.size());
        return new ParentHostelSummary(studentId, allocations, leaves);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ParentLeaveRequestView submitLeaveRequest(UUID orgId, UUID studentId, CreateParentLeaveRequest req) {
        AuthenticatedUser actor = requireLinkedParent(orgId, studentId);
        if (!req.expectedDepartureAt().isBefore(req.expectedReturnAt())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Expected departure time must precede expected return time");
        }
        StudentProfile student = studentRepository.findByIdAndOrganizationId(studentId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        UUID branchId = student.getBranch().getId();
        moduleActivationService.assertEnabledForWrite(orgId, branchId, ManagedModule.HOSTEL);

        BoardingAllocation alloc = allocationRepository.findByIdAndOrganizationIdAndBranchId(req.allocationId(), orgId, branchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Boarding allocation not found"));
        if (!alloc.getStudentProfileId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Allocation does not belong to linked child");
        }
        if (alloc.getStatus() != BoardingAllocationStatus.ACTIVE && alloc.getStatus() != BoardingAllocationStatus.SCHEDULED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Leave can only be requested for an active or scheduled allocation");
        }

        // Parent requests NEVER self-approve and NEVER record Gate departure (D8)
        HostelLeaveRequest saved = leaveRepository.saveAndFlush(HostelLeaveRequest.builder()
                .organizationId(orgId).branchId(branchId)
                .studentProfileId(studentId).allocationId(alloc.getId())
                .leaveType(req.leaveType()).reason(req.reason().trim())
                .destination(req.destination() == null || req.destination().isBlank() ? null : req.destination().trim())
                .contactPhone(req.contactPhone() == null || req.contactPhone().isBlank() ? null : req.contactPhone().trim())
                .expectedDepartureAt(req.expectedDepartureAt())
                .expectedReturnAt(req.expectedReturnAt())
                .status(HostelLeaveRequest.Status.PENDING_REVIEW)
                .guardianAuthRequired(false)
                .guardianAuthorisedAt(Instant.now())
                .requestedBy(actor.userId()).build());

        leaveHistoryRepository.saveAndFlush(HostelLeaveHistory.builder()
                .organizationId(orgId).branchId(branchId).leaveRequestId(saved.getId())
                .studentProfileId(studentId)
                .action("PARENT_REQUESTED").fromStatus(null).toStatus("PENDING_REVIEW")
                .reason("Submitted by linked parent via portal; awaiting staff approval")
                .actorUserId(actor.userId()).build());

        // Sanitized outbox event — NO sensitive reason narrative or destination in event payload
        outboxService.enqueue(new DomainEventOutboxService.EventEnvelope(
                orgId, branchId, "HOSTEL", "HOSTEL_LEAVE_PARENT_REQUESTED", 1,
                "HOSTEL_LEAVE_REQUEST", saved.getId(), actor.userId(),
                DomainEventOutbox.ActorSource.USER,
                "hostel-leave-parent-req:" + saved.getId(), null, Instant.now(),
                "{\"leaveRequestId\":\"" + saved.getId() + "\",\"leaveType\":\"" + saved.getLeaveType() + "\"}"
        ));

        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_LEAVE_PARENT_REQUESTED", "HOSTEL_LEAVE_REQUEST", saved.getId(),
                "type=" + saved.getLeaveType());

        return new ParentLeaveRequestView(saved.getId(), saved.getLeaveType(), saved.getExpectedDepartureAt(),
                saved.getExpectedReturnAt(), saved.getStatus(), true, saved.getCreatedAt());
    }

    private AuthenticatedUser requireLinkedParent(UUID orgId, UUID studentId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        boolean linked = parentMappingRepository
                .findByParentStudentAndOrganization(actor.userId(), studentId, orgId).isPresent();
        if (!linked) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only access hostel information for your linked children");
        }
        return actor;
    }
}
