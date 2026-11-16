package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminPermissionRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRepository;
import com.empuci.school_mgt_system.modules.support.dto.request.AdminTicketReplyRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketAssignmentRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketPriorityChangeRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketStatusChangeRequest;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketDetailResponse;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketSummaryResponse;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicketAttachment;
import com.empuci.school_mgt_system.modules.support.enums.HistoryAction;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.repository.*;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketQueryRepository.Filters;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketQueryRepository.Scope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Platform-staff operations across organizations. The platform permission
 * (PLATFORM_SUPPORT_*) is enforced by the admin controller's @PreAuthorize,
 * which uses the admin JWT only: a school JWT never reaches this code.
 * The acting admin id always comes from the authenticated admin principal.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportTicketAdminService {

    private static final String PERM_VIEW = "PLATFORM_SUPPORT_VIEW";

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketQueryRepository queryRepository;
    private final SupportTicketMessageRepository messageRepository;
    private final SupportTicketAttachmentRepository attachmentRepository;
    private final SupportTicketHistoryRepository historyRepository;
    private final SupportTicketCore core;
    private final SupportTicketMapper mapper;
    private final SupportNotifier notifier;
    private final SupportAttachmentService attachmentService;
    private final PlatformAdminRepository platformAdminRepository;
    private final PlatformAdminPermissionRepository adminPermissionRepository;

    @Transactional(readOnly = true)
    public Page<TicketSummaryResponse> list(Filters filters, Pageable pageable) {
        Page<SupportTicket> page = queryRepository.search(Scope.forPlatform(), filters, pageable);
        List<TicketSummaryResponse> rows = mapper.toSummaries(page.getContent(), SupportTicketMapper.Viewer.PLATFORM);
        return new PageImpl<>(rows, page.getPageable(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public TicketDetailResponse get(UUID ticketId) {
        return detail(load(ticketId));
    }

    @Transactional
    public TicketDetailResponse assign(UUID actorAdminId, UUID ticketId, TicketAssignmentRequest request) {
        SupportTicket ticket = load(ticketId);
        UUID newAssignee = request.assignedTo();
        UUID oldAssignee = ticket.getAssignedTo();

        if (Objects.equals(oldAssignee, newAssignee)) {
            return detail(ticket);                       // idempotent: no change, no history, no notification
        }
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("A closed ticket cannot be assigned.");
        }

        String agentName = null;
        if (newAssignee != null) {
            PlatformAdmin agent = platformAdminRepository.findById(newAssignee)
                    .filter(a -> "ACTIVE".equalsIgnoreCase(a.getStatus()))
                    .orElseThrow(() -> new ResourceNotFoundException("Support agent not found or not active"));
            if (!adminPermissionRepository.findPermissionCodesByAdminId(newAssignee).contains(PERM_VIEW)) {
                throw new ConflictException("That administrator does not have support permissions.");
            }
            agentName = ((agent.getFirstName() == null ? "" : agent.getFirstName()) + " "
                    + (agent.getLastName() == null ? "" : agent.getLastName())).trim();
        }

        ticket.setAssignedTo(newAssignee);
        ticket.setUpdatedAt(Instant.now());
        core.history(ticket.getId(), SenderType.PLATFORM_ADMIN, actorAdminId,
                newAssignee == null ? HistoryAction.UNASSIGNED : HistoryAction.ASSIGNED,
                oldAssignee == null ? null : oldAssignee.toString(),
                newAssignee == null ? null : newAssignee.toString(),
                newAssignee == null ? "Unassigned" : "Assigned to " + agentName);
        ticket = core.save(ticket);

        if (newAssignee != null) {
            notifier.toAgent(ticket, newAssignee, "Ticket assigned to you", "A support ticket was assigned to you.");
            notifier.toCustomer(ticket, "Your ticket was assigned",
                    "A support agent has been assigned to your ticket.");
        }
        return detail(ticket);
    }

    @Transactional
    public TicketDetailResponse changeStatus(UUID actorAdminId, UUID ticketId, TicketStatusChangeRequest request) {
        SupportTicket ticket = load(ticketId);
        TicketStatus from = ticket.getStatus();
        TicketStatus to = request.status();

        if (from == to) {
            throw new ConflictException("The ticket is already " + to + ".");
        }
        if (!TicketWorkflow.canAgentTransition(from, to)) {
            throw new ConflictException("A ticket cannot move from " + from + " to " + to + ".");
        }

        core.applyStatus(ticket, to, SenderType.PLATFORM_ADMIN, actorAdminId, request.note());
        ticket = core.save(ticket);

        switch (to) {
            case WAITING_FOR_CUSTOMER -> notifier.toCustomer(ticket, "More information needed",
                    "Support needs more information from you to continue.");
            case RESOLVED -> notifier.toCustomer(ticket, "Your ticket was resolved",
                    "Your ticket has been marked as resolved. You can reopen it if the problem continues.");
            case CLOSED -> notifier.toCustomer(ticket, "Your ticket was closed",
                    "Your ticket has been closed.");
            default -> { /* internal workflow steps do not notify the customer */ }
        }
        return detail(ticket);
    }

    @Transactional
    public TicketDetailResponse changePriority(UUID actorAdminId, UUID ticketId, TicketPriorityChangeRequest request) {
        SupportTicket ticket = load(ticketId);
        if (ticket.getPriority() == request.priority()) {
            return detail(ticket);
        }
        String old = ticket.getPriority().name();
        ticket.setPriority(request.priority());
        ticket.setUpdatedAt(Instant.now());
        core.history(ticket.getId(), SenderType.PLATFORM_ADMIN, actorAdminId,
                HistoryAction.PRIORITY_CHANGED, old, request.priority().name(), request.note());
        return detail(core.save(ticket));
    }

    @Transactional
    public TicketDetailResponse reply(UUID actorAdminId, UUID ticketId, AdminTicketReplyRequest request) {
        SupportTicket ticket = load(ticketId);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("This ticket is closed.");
        }

        core.message(ticket.getId(), SenderType.PLATFORM_ADMIN, actorAdminId, request.message(), request.internal());
        ticket.setUpdatedAt(Instant.now());
        ticket = core.save(ticket);

        if (!request.internal()) {
            notifier.toCustomer(ticket, "New reply from support", "Support replied to your ticket.");
        }
        // internal notes never notify the customer
        return detail(ticket);
    }

    @Transactional(readOnly = true)
    public SupportAttachmentService.Content downloadAttachment(UUID ticketId, UUID attachmentId) {
        load(ticketId);
        SupportTicketAttachment attachment = attachmentRepository.findByIdAndTicketId(attachmentId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found"));
        return attachmentService.load(attachment);
    }

    // ------------------------------------------------------------------

    private SupportTicket load(UUID ticketId) {
        return ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found"));
    }

    private TicketDetailResponse detail(SupportTicket ticket) {
        return mapper.toDetail(
                ticket,
                messageRepository.findAllByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId()),
                attachmentRepository.findAllByTicketIdOrderByCreatedAtAsc(ticket.getId()),
                historyRepository.findAllByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId()),
                SupportTicketMapper.Viewer.PLATFORM);
    }
}
