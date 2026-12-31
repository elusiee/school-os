package com.empuci.school_mgt_system.common.idempotency;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DomainIdempotencyServiceTest {

    @Test
    void replaysCompletedOperationAndRejectsPayloadConflictOrInProgress() {
        DomainIdempotencyOperationRepository repo = mock(DomainIdempotencyOperationRepository.class);
        DomainIdempotencyService service = new DomainIdempotencyService(repo);
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        String opId = "scan-001";
        String payload = "{\"tripId\":\"t1\",\"studentId\":\"s1\"}";

        when(repo.findByOrganizationIdAndDomainAndOperationId(orgId, "TRANSPORT", opId))
                .thenReturn(Optional.empty());
        when(repo.saveAndFlush(any())).thenAnswer(i -> {
            DomainIdempotencyOperation row = i.getArgument(0);
            if (row.getId() == null) row.setId(UUID.randomUUID());
            return row;
        });

        var claimed = service.claimOrReplay(orgId, branchId, "TRANSPORT", "BOARD", opId, actorId, payload, Duration.ofHours(1));
        assertThat(claimed.replay()).isFalse();
        assertThat(claimed.operation().getStatus()).isEqualTo(DomainIdempotencyOperation.Status.PROCESSING);

        // Simulate in-progress duplicate
        when(repo.findByOrganizationIdAndDomainAndOperationId(orgId, "TRANSPORT", opId))
                .thenReturn(Optional.of(claimed.operation()));
        assertThatThrownBy(() -> service.claimOrReplay(
                orgId, branchId, "TRANSPORT", "BOARD", opId, actorId, payload, Duration.ofHours(1)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("OPERATION_IN_PROGRESS");

        // Simulate completed operation (e.g. after JVM restart — new service instance reads DB)
        DomainIdempotencyOperation completed = DomainIdempotencyOperation.builder()
                .id(claimed.operation().getId())
                .organizationId(orgId)
                .domain("TRANSPORT")
                .operationId(opId)
                .payloadFingerprint(claimed.operation().getPayloadFingerprint())
                .status(DomainIdempotencyOperation.Status.COMPLETED)
                .responseStatus(201)
                .responseBody("{\"eventId\":\"ev-1\"}")
                .completedAt(Instant.now())
                .build();
        when(repo.findByOrganizationIdAndDomainAndOperationId(orgId, "TRANSPORT", opId))
                .thenReturn(Optional.of(completed));

        DomainIdempotencyService restartedService = new DomainIdempotencyService(repo);
        var replayed = restartedService.claimOrReplay(
                orgId, branchId, "TRANSPORT", "BOARD", opId, actorId, payload, Duration.ofHours(1));
        assertThat(replayed.replay()).isTrue();
        assertThat(replayed.operation().getResponseStatus()).isEqualTo(201);
        assertThat(replayed.operation().getResponseBody()).isEqualTo("{\"eventId\":\"ev-1\"}");

        // Conflicting payload with same key MUST fail with 409
        assertThatThrownBy(() -> restartedService.claimOrReplay(
                orgId, branchId, "TRANSPORT", "BOARD", opId, actorId, "{\"tripId\":\"t1\",\"studentId\":\"s2\"}", Duration.ofHours(1)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("IDEMPOTENCY_PAYLOAD_CONFLICT");
    }
}
