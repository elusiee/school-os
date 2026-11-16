package com.empuci.school_mgt_system.modules.support.repository;

import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, UUID> {

    /** Concurrency-safe: the database hands every caller a different number. */
    @Query(value = "SELECT nextval('support_ticket_number_seq')", nativeQuery = true)
    long nextTicketSequence();

    Optional<SupportTicket> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
