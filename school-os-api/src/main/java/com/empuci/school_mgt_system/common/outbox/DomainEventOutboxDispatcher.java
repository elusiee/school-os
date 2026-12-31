package com.empuci.school_mgt_system.common.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Multi-instance-safe outbox dispatcher using PostgreSQL {@code FOR UPDATE SKIP LOCKED}.
 * Dispatches only committed rows; failures back off exponentially and move to
 * {@code DEAD_LETTER} after the configured maximum attempts.
 *
 * <p>Unhandled events are NEVER silently marked {@code PUBLISHED} unless explicitly listed
 * in {@code app.outbox.unhandled-allowed-event-types}. Otherwise they transition to
 * {@code FAILED} (and {@code DEAD_LETTER} after {@code maxAttempts}) with
 * {@code lastError = "NO_HANDLER_REGISTERED: <eventType>"} so missing consumers are visible
 * operationally without losing events or requiring a schema change.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DomainEventOutboxDispatcher {

    private static final String WORKER_ID = "outbox-" + UUID.randomUUID().toString().substring(0, 8);

    private final DomainEventOutboxRepository repository;
    private final List<DomainEventHandler> handlers;

    @Value("${app.outbox.batch-size:25}")
    private int batchSize;

    @Value("${app.outbox.max-attempts:8}")
    private int maxAttempts;

    @Value("${app.outbox.unhandled-allowed-event-types:}")
    private String unhandledAllowedEventTypes = "";

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:15000}")
    public void scheduledDispatch() {
        dispatchBatch();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public int dispatchBatch() {
        Instant now = Instant.now();
        Set<String> allowedNoHandler = parseAllowedNoHandler();
        List<DomainEventOutbox> batch = repository.lockNextBatch(now, Math.max(1, batchSize));
        int published = 0;
        for (DomainEventOutbox event : batch) {
            event.setStatus(DomainEventOutbox.Status.PROCESSING);
            event.setLockedBy(WORKER_ID);
            event.setLockedAt(now);
            int attempt = (event.getAttemptCount() == null ? 0 : event.getAttemptCount()) + 1;
            event.setAttemptCount(attempt);
            try {
                int matched = 0;
                if (handlers != null) {
                    for (DomainEventHandler handler : handlers) {
                        if (handler.supports(event)) {
                            matched++;
                            handler.handle(event);
                        }
                    }
                }
                if (matched == 0 && !allowedNoHandler.contains(event.getEventType())) {
                    String err = "NO_HANDLER_REGISTERED: " + event.getEventType();
                    log.warn("Outbox event {} ({}) has no registered handler (attempt {}/{})",
                            event.getId(), event.getEventType(), attempt, maxAttempts);
                    markFailure(event, attempt, err);
                } else {
                    if (matched == 0) {
                        log.debug("Outbox event {} ({}) allowed without handler", event.getId(), event.getEventType());
                    }
                    event.setStatus(DomainEventOutbox.Status.PUBLISHED);
                    event.setPublishedAt(Instant.now());
                    event.setLastError(null);
                    published++;
                }
            } catch (RuntimeException ex) {
                log.error("Outbox dispatch failed for event {} ({}) attempt {}",
                        event.getId(), event.getEventType(), attempt, ex);
                String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                markFailure(event, attempt, msg);
            } finally {
                event.setLockedBy(null);
                event.setLockedAt(null);
                repository.save(event);
            }
        }
        return published;
    }

    private void markFailure(DomainEventOutbox event, int attempt, String error) {
        String safe = error == null ? "UNKNOWN_ERROR" : error;
        event.setLastError(safe.length() > 1000 ? safe.substring(0, 1000) : safe);
        if (attempt >= maxAttempts) {
            event.setStatus(DomainEventOutbox.Status.DEAD_LETTER);
        } else {
            event.setStatus(DomainEventOutbox.Status.FAILED);
            long backoffSeconds = Math.min(3600L, 10L * (1L << Math.min(attempt - 1, 8)));
            event.setNextAttemptAt(Instant.now().plus(Duration.ofSeconds(backoffSeconds)));
        }
    }

    private Set<String> parseAllowedNoHandler() {
        if (unhandledAllowedEventTypes == null || unhandledAllowedEventTypes.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(unhandledAllowedEventTypes.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toUpperCase)
                .collect(Collectors.toSet());
    }
}
