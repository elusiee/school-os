package com.empuci.school_mgt_system.modules.support.repository;

import com.empuci.school_mgt_system.modules.support.entity.SupportTicketHistory;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Deliberately NOT a JpaRepository: it only exposes save() and reads, so no
 * code path can update or delete history rows.
 */
public interface SupportTicketHistoryRepository extends Repository<SupportTicketHistory, UUID> {

    SupportTicketHistory save(SupportTicketHistory entry);

    List<SupportTicketHistory> findAllByTicketIdOrderByCreatedAtAscIdAsc(UUID ticketId);
}
