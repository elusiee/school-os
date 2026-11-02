package com.empuci.school_mgt_system.modules.support.repository;

import com.empuci.school_mgt_system.modules.support.entity.SupportTicketMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportTicketMessageRepository extends JpaRepository<SupportTicketMessage, UUID> {

    List<SupportTicketMessage> findAllByTicketIdOrderByCreatedAtAscIdAsc(UUID ticketId);

    /** School-facing history: internal notes are excluded IN THE QUERY, not filtered afterwards. */
    List<SupportTicketMessage> findAllByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(UUID ticketId);

    Optional<SupportTicketMessage> findByIdAndTicketId(UUID id, UUID ticketId);

    /** Rows of [ticketId, count] for one page of tickets: a single query, no N+1. */
    @Query("""
    SELECT m.ticketId, COUNT(m)
    FROM SupportTicketMessage m
    WHERE m.ticketId IN :ticketIds
      AND (:includeInternal = TRUE OR m.internal = FALSE)
    GROUP BY m.ticketId
    """)
    List<Object[]> countByTicket(
            @Param("ticketIds") Collection<UUID> ticketIds,
            @Param("includeInternal") boolean includeInternal
    );
}
