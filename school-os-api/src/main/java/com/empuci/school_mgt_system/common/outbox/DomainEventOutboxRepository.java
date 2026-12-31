package com.empuci.school_mgt_system.common.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DomainEventOutboxRepository extends JpaRepository<DomainEventOutbox, UUID> {

    Optional<DomainEventOutbox> findByOrganizationIdAndIdempotencyKey(UUID organizationId, String idempotencyKey);

    Optional<DomainEventOutbox> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<DomainEventOutbox> findTop100ByOrganizationIdAndStatusOrderByRecordedAtDesc(
            UUID organizationId, DomainEventOutbox.Status status);

    List<DomainEventOutbox> findTop100ByOrganizationIdOrderByRecordedAtDesc(UUID organizationId);

    long countByOrganizationIdAndStatus(UUID organizationId, DomainEventOutbox.Status status);

    @Query(value = """
        SELECT * FROM domain_event_outbox
        WHERE status IN ('PENDING', 'FAILED')
          AND next_attempt_at <= :now
        ORDER BY recorded_at ASC
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<DomainEventOutbox> lockNextBatch(@Param("now") Instant now, @Param("batchSize") int batchSize);
}
