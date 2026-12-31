package com.empuci.school_mgt_system.common.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class DomainEventOutboxTest {

    private DomainEventOutbox event(String domain, String type, int attempts) {
        return DomainEventOutbox.builder()
                .id(UUID.randomUUID())
                .organizationId(UUID.randomUUID())
                .domain(domain)
                .eventType(type)
                .aggregateType("TEST")
                .aggregateId(UUID.randomUUID())
                .idempotencyKey("k-" + UUID.randomUUID())
                .status(DomainEventOutbox.Status.PENDING)
                .attemptCount(attempts)
                .occurredAt(Instant.now())
                .recordedAt(Instant.now())
                .nextAttemptAt(Instant.now())
                .build();
    }

    @Test
    void enqueueRequiresExistingTransactionSoUncommittedEventsCannotEscape() throws Exception {
        Method enqueue = DomainEventOutboxService.class.getMethod("enqueue", DomainEventOutboxService.EventEnvelope.class);
        Transactional tx = enqueue.getAnnotation(Transactional.class);
        assertThat(tx).isNotNull();
        assertThat(tx.propagation()).isEqualTo(Propagation.MANDATORY);
        assertThat(tx.transactionManager()).isEqualTo("schoolTransactionManager");
    }

    @Test
    void dispatcherNeverMarksUnhandledEventsPublishedUnlessExplicitlyAllowlisted() {
        DomainEventOutboxRepository repo = mock(DomainEventOutboxRepository.class);
        DomainEventOutbox unhandled = event("HOSTEL", "HOSTEL_LEAVE_APPROVED", 0);
        DomainEventOutbox deadLetterUnhandled = event("TRANSPORT", "TRANSPORT_ALLOCATION_APPROVED", 2);
        DomainEventOutbox allowlisted = event("HOSTEL", "INFO_ONLY_EVENT", 0);

        when(repo.lockNextBatch(any(), anyInt()))
                .thenReturn(List.of(unhandled, deadLetterUnhandled, allowlisted));

        DomainEventOutboxDispatcher dispatcher = new DomainEventOutboxDispatcher(repo, List.of());
        ReflectionTestUtils.setField(dispatcher, "batchSize", 25);
        ReflectionTestUtils.setField(dispatcher, "maxAttempts", 3);
        ReflectionTestUtils.setField(dispatcher, "unhandledAllowedEventTypes", "INFO_ONLY_EVENT");

        int published = dispatcher.dispatchBatch();

        assertThat(published).isEqualTo(1);
        assertThat(unhandled.getStatus()).isEqualTo(DomainEventOutbox.Status.FAILED);
        assertThat(unhandled.getPublishedAt()).isNull();
        assertThat(unhandled.getLastError()).contains("NO_HANDLER_REGISTERED: HOSTEL_LEAVE_APPROVED");
        assertThat(deadLetterUnhandled.getStatus()).isEqualTo(DomainEventOutbox.Status.DEAD_LETTER);
        assertThat(deadLetterUnhandled.getLastError()).contains("NO_HANDLER_REGISTERED");
        assertThat(allowlisted.getStatus()).isEqualTo(DomainEventOutbox.Status.PUBLISHED);
    }

    @Test
    void dispatcherPublishesAndHandlesFailuresWithBackoff() {
        DomainEventOutboxRepository repo = mock(DomainEventOutboxRepository.class);
        DomainEventHandler okHandler = mock(DomainEventHandler.class);
        DomainEventHandler failHandler = mock(DomainEventHandler.class);

        DomainEventOutbox okEvent = event("HOSTEL", "TEST_OK", 0);
        DomainEventOutbox failEvent = event("TRANSPORT", "TEST_FAIL", 0);

        when(repo.lockNextBatch(any(), anyInt())).thenReturn(List.of(okEvent, failEvent));
        when(okHandler.supports(okEvent)).thenReturn(true);
        when(okHandler.supports(failEvent)).thenReturn(false);
        when(failHandler.supports(okEvent)).thenReturn(false);
        when(failHandler.supports(failEvent)).thenReturn(true);
        doThrow(new RuntimeException("downstream down")).when(failHandler).handle(failEvent);

        DomainEventOutboxDispatcher dispatcher = new DomainEventOutboxDispatcher(repo, List.of(okHandler, failHandler));
        ReflectionTestUtils.setField(dispatcher, "batchSize", 25);
        ReflectionTestUtils.setField(dispatcher, "maxAttempts", 3);

        int published = dispatcher.dispatchBatch();
        assertThat(published).isEqualTo(1);
        assertThat(okEvent.getStatus()).isEqualTo(DomainEventOutbox.Status.PUBLISHED);
        assertThat(okEvent.getPublishedAt()).isNotNull();
        assertThat(failEvent.getStatus()).isEqualTo(DomainEventOutbox.Status.FAILED);
        assertThat(failEvent.getAttemptCount()).isEqualTo(1);
        assertThat(failEvent.getLastError()).contains("downstream down");
        assertThat(failEvent.getNextAttemptAt()).isAfter(Instant.now().minusSeconds(1));
    }
}
