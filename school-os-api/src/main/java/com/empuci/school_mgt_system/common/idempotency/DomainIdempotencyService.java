package com.empuci.school_mgt_system.common.idempotency;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Durable PostgreSQL-backed idempotency ledger (ADR-06A).
 *
 * <p>Unlike the legacy in-memory Caffeine {@code IdempotencyInterceptor}, records survive
 * JVM restarts and work across multiple API instances. Duplicate completed requests with
 * a matching payload fingerprint return the stored outcome; mismatched payloads fail with
 * {@code 409 Conflict}.</p>
 */
@Service
public class DomainIdempotencyService {

    private static final Duration DEFAULT_TTL = Duration.ofDays(30);

    private final DomainIdempotencyOperationRepository repository;

    public DomainIdempotencyService(DomainIdempotencyOperationRepository repository) {
        this.repository = repository;
    }

    public record ClaimResult(
            boolean replay,
            DomainIdempotencyOperation operation
    ) {}

    public String fingerprint(String canonicalPayload) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((canonicalPayload == null ? "" : canonicalPayload)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * Attempts to claim an idempotency slot.
     *
     * <ul>
     *   <li>If no row exists: inserts {@code PROCESSING} and returns {@code replay=false}.</li>
     *   <li>If a row exists with a different payload fingerprint: throws {@code 409 Conflict}.</li>
     *   <li>If a row exists in {@code COMPLETED} or {@code REJECTED}: returns {@code replay=true} with stored outcome.</li>
     *   <li>If a row exists in {@code PROCESSING}: throws {@code 409 Conflict}.</li>
     * </ul>
     */
    @Transactional(transactionManager = "schoolTransactionManager")
    public ClaimResult claimOrReplay(
            UUID organizationId,
            UUID branchId,
            String domain,
            String operationType,
            String operationId,
            UUID actorUserId,
            String canonicalPayload,
            Duration ttl
    ) {
        validateOperationId(operationId);
        String normalizedDomain = normalize(domain);
        String fp = fingerprint(canonicalPayload);

        var existingOpt = repository.findByOrganizationIdAndDomainAndOperationId(
                organizationId, normalizedDomain, operationId.trim());
        if (existingOpt.isPresent()) {
            return handleExisting(existingOpt.get(), fp);
        }

        DomainIdempotencyOperation op = DomainIdempotencyOperation.builder()
                .organizationId(organizationId)
                .branchId(branchId)
                .domain(normalizedDomain)
                .operationType(normalize(operationType))
                .operationId(operationId.trim())
                .actorUserId(actorUserId)
                .payloadFingerprint(fp)
                .status(DomainIdempotencyOperation.Status.PROCESSING)
                .expiresAt(Instant.now().plus(ttl == null ? DEFAULT_TTL : ttl))
                .build();
        try {
            return new ClaimResult(false, repository.saveAndFlush(op));
        } catch (DataIntegrityViolationException race) {
            DomainIdempotencyOperation winner = repository
                    .findByOrganizationIdAndDomainAndOperationId(organizationId, normalizedDomain, operationId.trim())
                    .orElseThrow(() -> race);
            return handleExisting(winner, fp);
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public DomainIdempotencyOperation complete(
            UUID id,
            int responseStatus,
            String responseBodyJson,
            UUID resourceId
    ) {
        DomainIdempotencyOperation op = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Idempotency operation not found"));
        op.setStatus(DomainIdempotencyOperation.Status.COMPLETED);
        op.setResponseStatus(responseStatus);
        op.setResponseBody(responseBodyJson);
        op.setResourceId(resourceId);
        op.setCompletedAt(Instant.now());
        return repository.saveAndFlush(op);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public DomainIdempotencyOperation reject(UUID id, int responseStatus, String responseBodyJson) {
        DomainIdempotencyOperation op = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Idempotency operation not found"));
        op.setStatus(DomainIdempotencyOperation.Status.REJECTED);
        op.setResponseStatus(responseStatus);
        op.setResponseBody(responseBodyJson);
        op.setCompletedAt(Instant.now());
        return repository.saveAndFlush(op);
    }

    private ClaimResult handleExisting(DomainIdempotencyOperation existing, String incomingFingerprint) {
        if (!existing.getPayloadFingerprint().trim().equalsIgnoreCase(incomingFingerprint)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "IDEMPOTENCY_PAYLOAD_CONFLICT: Operation ID was already used with a different request payload."
            );
        }
        if (existing.getStatus() == DomainIdempotencyOperation.Status.PROCESSING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "OPERATION_IN_PROGRESS: This operation is already being processed."
            );
        }
        return new ClaimResult(true, existing);
    }

    private void validateOperationId(String operationId) {
        if (operationId == null || operationId.isBlank()
                || operationId.trim().length() > 128
                || !operationId.trim().matches("[A-Za-z0-9._:-]+")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Operation ID must be 1-128 safe characters [A-Za-z0-9._:-]."
            );
        }
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency domain/type is required");
        }
        return value.trim().toUpperCase();
    }
}
