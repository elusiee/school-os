package com.empuci.school_mgt_system.modules.support;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.support.dto.request.CreateTicketRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketReplyRequest;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import com.empuci.school_mgt_system.modules.support.enums.TicketCategory;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.repository.*;
import com.empuci.school_mgt_system.modules.support.service.*;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Authorization and workflow rules of the school-facing service, with collaborators mocked. */
class SupportTicketServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private SupportTicketRepository ticketRepository;
    private SupportTicketQueryRepository queryRepository;
    private SupportTicketMessageRepository messageRepository;
    private SupportTicketAttachmentRepository attachmentRepository;
    private SupportTicketCore core;
    private SupportTicketMapper mapper;
    private SupportNotifier notifier;
    private AuthorizationService authorization;
    private SecurityContextHelper security;
    private SupportTicketService service;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(SupportTicketRepository.class);
        queryRepository = mock(SupportTicketQueryRepository.class);
        messageRepository = mock(SupportTicketMessageRepository.class);
        attachmentRepository = mock(SupportTicketAttachmentRepository.class);
        core = mock(SupportTicketCore.class);
        mapper = mock(SupportTicketMapper.class);
        notifier = mock(SupportNotifier.class);
        authorization = mock(AuthorizationService.class);
        security = mock(SecurityContextHelper.class);

        service = new SupportTicketService(
                ticketRepository, queryRepository, messageRepository, attachmentRepository,
                core, mapper, notifier, mock(SupportAttachmentService.class),
                mock(BranchRepository.class), authorization, security);

        when(security.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(userId, orgId, "user@school.test"));
        when(core.save(any())).thenAnswer(i -> i.getArgument(0));
        when(ticketRepository.nextTicketSequence()).thenReturn(1234L);
        when(mapper.toDetail(any(), any(), any(), any(), any())).thenReturn(null);
    }

    private SupportTicket ticket(UUID createdBy, TicketStatus status) {
        SupportTicket t = new SupportTicket();
        t.setId(UUID.randomUUID());
        t.setOrganizationId(orgId);
        t.setCreatedBy(createdBy);
        t.setStatus(status);
        t.setTicketNumber("SUP-001234");
        t.setSubject("subject");
        return t;
    }

    private void grantOwnOnly() {
        when(authorization.hasPermission(eq(userId), eq(orgId), any(), eq("SUPPORT_TICKET_VIEW_OWN"))).thenReturn(true);
    }

    @Test
    void createTakesOrganizationAndCreatorFromTheSessionAndStartsOpen() {
        service.create(new CreateTicketRequest("Cannot log in", "Details", TicketCategory.ACCOUNT_ACCESS, null));

        ArgumentCaptor<SupportTicket> captor = ArgumentCaptor.forClass(SupportTicket.class);
        verify(core).save(captor.capture());
        SupportTicket saved = captor.getValue();
        assertEquals(orgId, saved.getOrganizationId());
        assertEquals(userId, saved.getCreatedBy());
        assertEquals(TicketStatus.OPEN, saved.getStatus());
        assertEquals("SUP-001234", saved.getTicketNumber());
        verify(core).history(any(), eq(SenderType.SCHOOL_USER), eq(userId), any(), any(), eq("OPEN"), any());
    }

    @Test
    void ticketOfAnotherOrganizationLooksNonExistent() {
        grantOwnOnly();
        UUID ticketId = UUID.randomUUID();
        when(ticketRepository.findByIdAndOrganizationId(ticketId, orgId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.get(ticketId));
    }

    @Test
    void ownOnlyUserCannotOpenSomeoneElsesTicket() {
        grantOwnOnly();
        SupportTicket other = ticket(UUID.randomUUID(), TicketStatus.OPEN);
        when(ticketRepository.findByIdAndOrganizationId(other.getId(), orgId)).thenReturn(Optional.of(other));

        assertThrows(ResourceNotFoundException.class, () -> service.get(other.getId()));
    }

    @Test
    void userWithoutAnyViewPermissionCannotList() {
        assertThrows(AccessDeniedException.class, () ->
                service.list(SupportTicketQueryRepository.Filters.none(), PageRequest.of(0, 20)));
        verifyNoInteractions(queryRepository);
    }

    @Test
    void schoolDetailNeverLoadsInternalNotes() {
        grantOwnOnly();
        SupportTicket mine = ticket(userId, TicketStatus.OPEN);
        when(ticketRepository.findByIdAndOrganizationId(mine.getId(), orgId)).thenReturn(Optional.of(mine));
        when(messageRepository.findAllByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(mine.getId())).thenReturn(List.of());
        when(attachmentRepository.findPublicByTicketId(mine.getId())).thenReturn(List.of());

        service.get(mine.getId());

        verify(messageRepository).findAllByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(mine.getId());
        verify(messageRepository, never()).findAllByTicketIdOrderByCreatedAtAscIdAsc(any());
        verify(attachmentRepository, never()).findAllByTicketIdOrderByCreatedAtAsc(any());
    }

    @Test
    void cannotReplyToAClosedTicket() {
        grantOwnOnly();
        SupportTicket closed = ticket(userId, TicketStatus.CLOSED);
        when(ticketRepository.findByIdAndOrganizationId(closed.getId(), orgId)).thenReturn(Optional.of(closed));

        assertThrows(ConflictException.class, () -> service.reply(closed.getId(), new TicketReplyRequest("hello")));
        verify(core, never()).message(any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void customerReplyAlwaysPostsAPublicMessageAndWakesAWaitingTicket() {
        grantOwnOnly();
        SupportTicket waiting = ticket(userId, TicketStatus.WAITING_FOR_CUSTOMER);
        when(ticketRepository.findByIdAndOrganizationId(waiting.getId(), orgId)).thenReturn(Optional.of(waiting));

        service.reply(waiting.getId(), new TicketReplyRequest("here is more info"));

        verify(core).message(waiting.getId(), SenderType.SCHOOL_USER, userId, "here is more info", false);
        verify(core).applyStatus(eq(waiting), eq(TicketStatus.IN_PROGRESS), eq(SenderType.SCHOOL_USER), eq(userId), any());
    }
}
