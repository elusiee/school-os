package com.empuci.school_mgt_system.common.outbox;

/**
 * Consumer hook for committed outbox events. Handlers MUST be idempotent using
 * {@code event.getIdempotencyKey()} and {@code event.getOrganizationId()}.
 */
public interface DomainEventHandler {
    boolean supports(DomainEventOutbox event);
    void handle(DomainEventOutbox event);
}
