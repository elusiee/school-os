package com.empuci.school_mgt_system.modules.support;

import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicketHistory;
import com.empuci.school_mgt_system.modules.support.enums.HistoryAction;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketHistoryRepository;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketMessageRepository;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketRepository;
import com.empuci.school_mgt_system.modules.support.service.SupportTicketCore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SupportTicketCoreTest {

    private SupportTicketHistoryRepository historyRepository;
    private SupportTicketCore core;
    private final UUID actor = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        historyRepository = mock(SupportTicketHistoryRepository.class);
        core = new SupportTicketCore(
                mock(SupportTicketRepository.class),
                mock(SupportTicketMessageRepository.class),
                historyRepository);
    }

    private SupportTicket ticket(TicketStatus status) {
        SupportTicket t = new SupportTicket();
        t.setId(UUID.randomUUID());
        t.setStatus(status);
        return t;
    }

    @Test
    void resolvingSetsResolvedAtAndWritesHistory() {
        SupportTicket t = ticket(TicketStatus.IN_PROGRESS);

        core.applyStatus(t, TicketStatus.RESOLVED, SenderType.PLATFORM_ADMIN, actor, "fixed");

        assertEquals(TicketStatus.RESOLVED, t.getStatus());
        assertNotNull(t.getResolvedAt());
        assertNull(t.getClosedAt());

        ArgumentCaptor<SupportTicketHistory> captor = ArgumentCaptor.forClass(SupportTicketHistory.class);
        verify(historyRepository).save(captor.capture());
        assertEquals(HistoryAction.RESOLVED, captor.getValue().getAction());
        assertEquals("IN_PROGRESS", captor.getValue().getOldValue());
        assertEquals("RESOLVED", captor.getValue().getNewValue());
        assertEquals(actor, captor.getValue().getActorId());
    }

    @Test
    void closingKeepsResolvedAtAndSetsClosedAt() {
        SupportTicket t = ticket(TicketStatus.IN_PROGRESS);
        core.applyStatus(t, TicketStatus.RESOLVED, SenderType.PLATFORM_ADMIN, actor, null);
        var resolvedAt = t.getResolvedAt();

        core.applyStatus(t, TicketStatus.CLOSED, SenderType.PLATFORM_ADMIN, actor, null);

        assertEquals(resolvedAt, t.getResolvedAt());
        assertNotNull(t.getClosedAt());
    }

    @Test
    void movingBackToActiveWorkClearsBothTimestamps() {
        SupportTicket t = ticket(TicketStatus.IN_PROGRESS);
        core.applyStatus(t, TicketStatus.RESOLVED, SenderType.PLATFORM_ADMIN, actor, null);

        core.applyStatus(t, TicketStatus.IN_PROGRESS, SenderType.PLATFORM_ADMIN, actor, null);

        assertNull(t.getResolvedAt());
        assertNull(t.getClosedAt());
    }

    @Test
    void messagesAreTrimmedAndKeepTheInternalFlag() {
        SupportTicketMessageRepository messages = mock(SupportTicketMessageRepository.class);
        when(messages.save(any())).thenAnswer(i -> i.getArgument(0));
        SupportTicketCore c = new SupportTicketCore(mock(SupportTicketRepository.class), messages, historyRepository);

        var m = c.message(UUID.randomUUID(), SenderType.PLATFORM_ADMIN, actor, "  note  ", true);

        assertEquals("note", m.getMessage());
        assertTrue(m.isInternal());
    }
}
