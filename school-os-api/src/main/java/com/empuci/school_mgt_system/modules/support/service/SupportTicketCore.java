package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicketHistory;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicketMessage;
import com.empuci.school_mgt_system.modules.support.enums.HistoryAction;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketHistoryRepository;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketMessageRepository;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/** Shared write operations. Always called inside the caller's transaction. */
@Component
@RequiredArgsConstructor
public class SupportTicketCore {

    private final SupportTicketRepository ticketRepository;
    private final SupportTicketMessageRepository messageRepository;
    private final SupportTicketHistoryRepository historyRepository;

    /** Flushes immediately so a concurrent-update conflict surfaces here as a clean 409. */
    public SupportTicket save(SupportTicket ticket) {
        try {
            return ticketRepository.saveAndFlush(ticket);
        } catch (OptimisticLockingFailureException e) {
            throw new ConflictException(
                    "This ticket was just updated by someone else. Reload it and try again.");
        }
    }

    public void history(UUID ticketId, SenderType actorType, UUID actorId, HistoryAction action,
                        String oldValue, String newValue, String note) {
        SupportTicketHistory h = new SupportTicketHistory();
        h.setTicketId(ticketId);
        h.setActorType(actorType);
        h.setActorId(actorId);
        h.setAction(action);
        h.setOldValue(oldValue);
        h.setNewValue(newValue);
        h.setNote(note == null || note.isBlank() ? null : note.trim());
        historyRepository.save(h);
    }

    public SupportTicketMessage message(UUID ticketId, SenderType senderType, UUID senderId,
                                        String text, boolean internal) {
        SupportTicketMessage m = new SupportTicketMessage();
        m.setTicketId(ticketId);
        m.setSenderType(senderType);
        m.setSenderId(senderId);
        m.setMessage(text.trim());
        m.setInternal(internal);
        return messageRepository.save(m);
    }

    /**
     * Applies a status the workflow has ALREADY approved: keeps resolved_at /
     * closed_at consistent and writes the history row.
     */
    public void applyStatus(SupportTicket t, TicketStatus to, SenderType actorType, UUID actorId, String note) {
        TicketStatus from = t.getStatus();
        Instant now = Instant.now();

        t.setStatus(to);
        switch (to) {
            case RESOLVED -> {
                t.setResolvedAt(now);
                t.setClosedAt(null);
            }
            case CLOSED -> t.setClosedAt(now);
            default -> {
                t.setResolvedAt(null);
                t.setClosedAt(null);
            }
        }
        t.setUpdatedAt(now);

        HistoryAction action = switch (to) {
            case RESOLVED -> HistoryAction.RESOLVED;
            case CLOSED -> HistoryAction.CLOSED;
            default -> HistoryAction.STATUS_CHANGED;
        };
        history(t.getId(), actorType, actorId, action, from.name(), to.name(), note);
    }
}
