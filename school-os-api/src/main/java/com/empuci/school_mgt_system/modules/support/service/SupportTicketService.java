package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.support.dto.request.CreateTicketRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketReopenRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketReplyRequest;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketAttachmentResponse;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketDetailResponse;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketSummaryResponse;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicketAttachment;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicketMessage;
import com.empuci.school_mgt_system.modules.support.enums.HistoryAction;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import com.empuci.school_mgt_system.modules.support.enums.TicketPriority;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.repository.*;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketQueryRepository.Filters;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketQueryRepository.Scope;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * School-facing ticket operations. Every method:
 *  - takes the organization and the user from the authenticated session, never from the request;
 *  - re-checks that the ticket is visible to THIS user (ticket ids are identifiers, not credentials);
 *  - answers "not found" for tickets outside the caller's scope, so existence never leaks.
 * Method-level permission codes are enforced by the controller's @PreAuthorize.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportTicketService {

    public static final String PERM_VIEW = "SUPPORT_TICKET_VIEW";
    public static final String PERM_VIEW_OWN = "SUPPORT_TICKET_VIEW_OWN";

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketQueryRepository queryRepository;
    private final SupportTicketMessageRepository messageRepository;
    private final SupportTicketAttachmentRepository attachmentRepository;
    private final SupportTicketCore core;
    private final SupportTicketMapper mapper;
    private final SupportNotifier notifier;
    private final SupportAttachmentService attachmentService;
    private final BranchRepository branchRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;

    @Value("${app.support.reopen-window-days:30}")
    private long reopenWindowDays;

    // ------------------------------------------------------------------
    // Create / read
    // ------------------------------------------------------------------

    @Transactional
    public TicketDetailResponse create(CreateTicketRequest request) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        UUID organizationId = user.organizationId();
        UUID branchId = resolveBranch(user, request.branchId());

        SupportTicket ticket = new SupportTicket();
        ticket.setOrganizationId(organizationId);          // from the session, never the request
        ticket.setCreatedBy(user.userId());                // from the session, never the request
        ticket.setBranchId(branchId);
        ticket.setSubject(request.subject().trim());
        ticket.setDescription(request.description().trim());
        ticket.setCategory(request.category());
        ticket.setPriority(defaultPriority());
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setTicketNumber(String.format("SUP-%06d", ticketRepository.nextTicketSequence()));

        ticket = core.save(ticket);

        core.history(ticket.getId(), SenderType.SCHOOL_USER, user.userId(),
                HistoryAction.CREATED, null, TicketStatus.OPEN.name(), null);

        notifier.toCustomer(ticket, "Support ticket received",
                "We received your request and will reply as soon as possible.");
        notifier.toSupportTeam(ticket, "New support ticket",
                "A new " + ticket.getCategory() + " ticket was opened.");

        return detail(ticket);
    }

    @Transactional(readOnly = true)
    public Page<TicketSummaryResponse> list(Filters filters, Pageable pageable) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        Visibility v = visibility(user);
        if (!v.any()) {
            throw new AccessDeniedException("You are not allowed to view support tickets");
        }

        // Scope + filters are part of the SQL WHERE clause, so paging and totals only cover visible tickets.
        Page<SupportTicket> page = queryRepository.search(
                Scope.school(user.organizationId(), v.orgWide, v.branchWide ? v.branchId : null,
                        v.own ? user.userId() : null),
                schoolFilters(filters),
                pageable);

        return mapPage(page);
    }

    @Transactional(readOnly = true)
    public TicketDetailResponse get(UUID ticketId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        return detail(loadVisible(ticketId, user));
    }

    // ------------------------------------------------------------------
    // Reply / reopen / attachments
    // ------------------------------------------------------------------

    @Transactional
    public TicketDetailResponse reply(UUID ticketId, TicketReplyRequest request) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        SupportTicket ticket = loadVisible(ticketId, user);

        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("This ticket is closed. Reopen it before replying.");
        }
        if (ticket.getStatus() == TicketStatus.RESOLVED) {
            throw new ConflictException("This ticket is resolved. Reopen it to continue the conversation.");
        }

        // The school API has no "internal" flag, so a school user can only ever post public messages.
        core.message(ticket.getId(), SenderType.SCHOOL_USER, user.userId(), request.message(), false);

        TicketStatus next = TicketWorkflow.afterCustomerReply(ticket.getStatus());
        if (next != ticket.getStatus()) {
            core.applyStatus(ticket, next, SenderType.SCHOOL_USER, user.userId(), "Customer replied");
        } else {
            ticket.setUpdatedAt(Instant.now());
        }
        ticket = core.save(ticket);

        notifier.toSupportTeam(ticket, "Customer replied", "The customer replied to the ticket.");
        return detail(ticket);
    }

    @Transactional
    public TicketDetailResponse reopen(UUID ticketId, TicketReopenRequest request) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        SupportTicket ticket = loadVisible(ticketId, user);

        if (!ticket.getStatus().isReopenable()) {
            throw new ConflictException("Only resolved or closed tickets can be reopened.");
        }
        if (ticket.getStatus() == TicketStatus.CLOSED && ticket.getClosedAt() != null
                && Duration.between(ticket.getClosedAt(), Instant.now()).toDays() > reopenWindowDays) {
            throw new ConflictException("This ticket was closed more than " + reopenWindowDays
                    + " days ago and cannot be reopened. Please open a new ticket.");
        }

        TicketStatus from = ticket.getStatus();
        TicketStatus to = TicketWorkflow.afterReopen(ticket.getAssignedTo() != null);

        ticket.setStatus(to);
        ticket.setResolvedAt(null);
        ticket.setClosedAt(null);
        ticket.setUpdatedAt(Instant.now());

        core.message(ticket.getId(), SenderType.SCHOOL_USER, user.userId(),
                "Ticket reopened: " + request.reason().trim(), false);
        core.history(ticket.getId(), SenderType.SCHOOL_USER, user.userId(),
                HistoryAction.REOPENED, from.name(), to.name(), request.reason());
        ticket = core.save(ticket);

        notifier.toSupportTeam(ticket, "Ticket reopened", "The customer reopened the ticket.");
        return detail(ticket);
    }

    @Transactional
    public TicketAttachmentResponse uploadAttachment(UUID ticketId, MultipartFile file, UUID messageId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        SupportTicket ticket = loadVisible(ticketId, user);

        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("This ticket is closed. Reopen it before uploading files.");
        }

        if (messageId != null) {
            SupportTicketMessage message = messageRepository.findByIdAndTicketId(messageId, ticketId)
                    .filter(m -> !m.isInternal())
                    .orElseThrow(() -> new ResourceNotFoundException("Message not found"));
            if (message.getSenderType() != SenderType.SCHOOL_USER
                    || !Objects.equals(message.getSenderId(), user.userId())) {
                throw new ResourceNotFoundException("Message not found");
            }
        }

        SupportTicketAttachment saved = attachmentService.store(
                ticket.getOrganizationId(), ticketId, messageId,
                SenderType.SCHOOL_USER, user.userId(), file);
        return mapper.toAttachment(saved, SupportTicketMapper.Viewer.SCHOOL);
    }

    @Transactional(readOnly = true)
    public SupportAttachmentService.Content downloadAttachment(UUID ticketId, UUID attachmentId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        loadVisible(ticketId, user);   // ticket-level authorization on EVERY download

        // Only attachments that are not tied to an internal note.
        SupportTicketAttachment attachment = attachmentRepository.findPublicByTicketId(ticketId).stream()
                .filter(a -> a.getId().equals(attachmentId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found"));
        return attachmentService.load(attachment);
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private Page<TicketSummaryResponse> mapPage(Page<SupportTicket> page) {
        java.util.List<TicketSummaryResponse> rows =
                mapper.toSummaries(page.getContent(), SupportTicketMapper.Viewer.SCHOOL);
        return new org.springframework.data.domain.PageImpl<>(rows, page.getPageable(), page.getTotalElements());
    }

    private TicketDetailResponse detail(SupportTicket ticket) {
        return mapper.toDetail(
                ticket,
                messageRepository.findAllByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(ticket.getId()),
                attachmentRepository.findPublicByTicketId(ticket.getId()),
                null,                                   // history is platform-only
                SupportTicketMapper.Viewer.SCHOOL);
    }

    private TicketPriority defaultPriority() {
        return TicketPriority.NORMAL;                   // priority is changed only by platform support staff
    }

    /** Never trust a client-supplied platform field: school filters drop platform-only ones. */
    private static Filters schoolFilters(Filters f) {
        return new Filters(f.status(), f.category(), f.priority(), f.createdFrom(), f.createdTo(),
                f.search(), null, null, null, false);
    }

    private SupportTicket loadVisible(UUID ticketId, AuthenticatedUser user) {
        SupportTicket ticket = ticketRepository.findByIdAndOrganizationId(ticketId, user.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found"));

        Visibility v = visibility(user);
        boolean visible = v.orgWide
                || (v.branchWide && ticket.getBranchId() != null && ticket.getBranchId().equals(v.branchId))
                || (v.own && ticket.getCreatedBy().equals(user.userId()));
        if (!visible) {
            throw new ResourceNotFoundException("Ticket not found");   // same answer as "does not exist"
        }
        return ticket;
    }

    private record Visibility(boolean orgWide, boolean branchWide, boolean own, UUID branchId) {
        boolean any() {
            return orgWide || branchWide || own;
        }
    }

    private Visibility visibility(AuthenticatedUser user) {
        UUID branchId = BranchContext.getBranchId();
        boolean orgWide = authorizationService.hasOrganizationPermission(
                user.userId(), user.organizationId(), branchId, PERM_VIEW);
        boolean branchWide = !orgWide && branchId != null && authorizationService.hasPermission(
                user.userId(), user.organizationId(), branchId, PERM_VIEW);
        boolean own = authorizationService.hasPermission(
                user.userId(), user.organizationId(), branchId, PERM_VIEW_OWN);
        return new Visibility(orgWide, branchWide, own, branchId);
    }

    private UUID resolveBranch(AuthenticatedUser user, UUID requestedBranchId) {
        UUID active = BranchContext.getBranchId();
        if (requestedBranchId == null) {
            return active;
        }
        branchRepository.findByIdAndOrganizationId(requestedBranchId, user.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));

        boolean allowed = authorizationService.hasOrganizationScope(user.userId(), user.organizationId())
                || authorizationService.hasBranchAccess(user.userId(), user.organizationId(), requestedBranchId);
        if (!allowed) {
            throw new AccessDeniedException("You do not have access to that branch");
        }
        return requestedBranchId;
    }
}
