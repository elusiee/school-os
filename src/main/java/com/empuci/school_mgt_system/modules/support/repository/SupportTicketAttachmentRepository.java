package com.empuci.school_mgt_system.modules.support.repository;

import com.empuci.school_mgt_system.modules.support.entity.SupportTicketAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportTicketAttachmentRepository extends JpaRepository<SupportTicketAttachment, UUID> {

    List<SupportTicketAttachment> findAllByTicketIdOrderByCreatedAtAsc(UUID ticketId);

    long countByTicketId(UUID ticketId);

    Optional<SupportTicketAttachment> findByIdAndTicketId(UUID id, UUID ticketId);

    /**
     * Attachments of a ticket that school users may see: not attached to an
     * internal note (an attachment with no message is always public).
     */
    @Query("""
    SELECT a
    FROM SupportTicketAttachment a
    WHERE a.ticketId = :ticketId
      AND (a.messageId IS NULL
           OR a.messageId NOT IN (SELECT m.id FROM SupportTicketMessage m
                                  WHERE m.ticketId = :ticketId AND m.internal = TRUE))
    ORDER BY a.createdAt ASC
    """)
    List<SupportTicketAttachment> findPublicByTicketId(@Param("ticketId") UUID ticketId);
}
