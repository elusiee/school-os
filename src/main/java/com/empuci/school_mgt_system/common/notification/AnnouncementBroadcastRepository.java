//package com.empuci.school_mgt_system.common.notification;
//
//import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;
//import org.springframework.data.domain.Page;
//import org.springframework.data.domain.Pageable;
//import org.springframework.data.jpa.repository.JpaRepository;
//import org.springframework.data.jpa.repository.Modifying;
//import org.springframework.data.jpa.repository.Query;
//import org.springframework.data.repository.query.Param;
//import org.springframework.transaction.annotation.Transactional;
//
//import java.time.Instant;
//import java.util.Optional;
//import java.util.UUID;
//
///**
// * All state transitions used by the worker are single, guarded UPDATE
// * statements (guarded by status and claim_token) so that several application
// * instances can run the worker at once without stepping on each other.
// */
//public interface AnnouncementBroadcastRepository
//        extends JpaRepository<AnnouncementBroadcast, UUID> {
//
//    // ------------------------------------------------------------------
//    // Reads for the API
//    // ------------------------------------------------------------------
//
//    @Query("""
//    SELECT b
//    FROM AnnouncementBroadcast b
//    WHERE b.organization.id = :organizationId
//      AND (
//          :branchId IS NULL
//          OR b.branch IS NULL
//          OR b.branch.id = :branchId
//      )
//    ORDER BY b.createdAt DESC
//    """)
//    Page<AnnouncementBroadcast> findVisibleBroadcasts(
//            @Param("organizationId") UUID organizationId,
//            @Param("branchId") UUID branchId,
//            Pageable pageable
//    );
//
//    @Query("""
//    SELECT b
//    FROM AnnouncementBroadcast b
//    WHERE b.organization.id = :organizationId
//      AND b.dispatchStatus = :status
//      AND (
//          :branchId IS NULL
//          OR b.branch IS NULL
//          OR b.branch.id = :branchId
//      )
//    ORDER BY b.createdAt DESC
//    """)
//    Page<AnnouncementBroadcast> findVisibleBroadcastsByStatus(
//            @Param("organizationId") UUID organizationId,
//            @Param("branchId") UUID branchId,
//            @Param("status") AnnouncementBroadcast.BroadcastStatus status,
//            Pageable pageable
//    );
//
//    @Query("""
//    SELECT b
//    FROM AnnouncementBroadcast b
//    WHERE b.id = :broadcastId
//      AND b.organization.id = :organizationId
//      AND (
//          :branchId IS NULL
//          OR b.branch IS NULL
//          OR b.branch.id = :branchId
//      )
//    """)
//    Optional<AnnouncementBroadcast> findVisibleBroadcast(
//            @Param("broadcastId") UUID broadcastId,
//            @Param("organizationId") UUID organizationId,
//            @Param("branchId") UUID branchId
//    );
//
//    /** Everything the worker needs, loaded eagerly because the worker runs outside a session. */
//    @Query("""
//    SELECT b
//    FROM AnnouncementBroadcast b
//    JOIN FETCH b.organization
//    LEFT JOIN FETCH b.branch
//    JOIN FETCH b.createdBy
//    WHERE b.id = :id
//    """)
//    Optional<AnnouncementBroadcast> findForDelivery(@Param("id") UUID id);
//
//    @Query("SELECT b.attemptCount FROM AnnouncementBroadcast b WHERE b.id = :id")
//    Optional<Integer> findAttemptCount(@Param("id") UUID id);
//
//    // ------------------------------------------------------------------
//    // User-driven transitions
//    // ------------------------------------------------------------------
//
//    /** DRAFT -> PENDING. Returns 0 if the row is not a draft of that organization. */
//    @Transactional
//    @Modifying(clearAutomatically = true, flushAutomatically = true)
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET dispatch_status = 'PENDING',
//           attempt_count = 0,
//           next_attempt_at = NULL,
//           dispatch_error = NULL,
//           last_error = NULL,
//           dispatched_at = NULL,
//           claim_token = NULL,
//           claimed_at = NULL,
//           updated_at = :now
//     WHERE id = :id
//       AND organization_id = :organizationId
//       AND dispatch_status = 'DRAFT'
//    """, nativeQuery = true)
//    int queueDraft(
//            @Param("id") UUID id,
//            @Param("organizationId") UUID organizationId,
//            @Param("now") Instant now
//    );
//
//    /**
//     * FAILED / PARTIALLY_FAILED -> PENDING (manual retry). Deliveries that were
//     * already SENT stay SENT, so only the failed ones are tried again.
//     */
//    @Transactional
//    @Modifying(clearAutomatically = true, flushAutomatically = true)
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET dispatch_status = 'PENDING',
//           attempt_count = 0,
//           next_attempt_at = NULL,
//           dispatched_at = NULL,
//           claim_token = NULL,
//           claimed_at = NULL,
//           updated_at = :now
//     WHERE id = :id
//       AND organization_id = :organizationId
//       AND dispatch_status IN ('FAILED', 'PARTIALLY_FAILED')
//    """, nativeQuery = true)
//    int requeueFinished(
//            @Param("id") UUID id,
//            @Param("organizationId") UUID organizationId,
//            @Param("now") Instant now
//    );
//
//    // ------------------------------------------------------------------
//    // Worker transitions
//    // ------------------------------------------------------------------
//
//    /**
//     * Atomically claims the next due PENDING broadcast (PENDING -> PROCESSING).
//     * FOR UPDATE SKIP LOCKED lets several instances poll at once; each gets a
//     * different row.
//     */
//    @Transactional
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET dispatch_status = 'PROCESSING',
//           claim_token = :claimToken,
//           claimed_at = :now,
//           attempt_count = attempt_count + 1,
//           delivery_started_at = COALESCE(delivery_started_at, :now),
//           next_attempt_at = NULL,
//           updated_at = :now
//     WHERE id = (
//            SELECT id
//              FROM announcement_broadcasts
//             WHERE dispatch_status = 'PENDING'
//               AND (next_attempt_at IS NULL OR next_attempt_at <= :now)
//             ORDER BY COALESCE(next_attempt_at, created_at)
//             LIMIT 1
//               FOR UPDATE SKIP LOCKED
//       )
//    RETURNING id
//    """, nativeQuery = true)
//    Optional<UUID> claimNextPending(
//            @Param("claimToken") UUID claimToken,
//            @Param("now") Instant now
//    );
//
//    /** Heartbeat: keeps the lease alive while a long broadcast is being delivered. */
//    @Transactional
//    @Modifying
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET claimed_at = :now,
//           updated_at = :now
//     WHERE id = :id
//       AND dispatch_status = 'PROCESSING'
//       AND claim_token = :claimToken
//    """, nativeQuery = true)
//    int renewClaim(
//            @Param("id") UUID id,
//            @Param("claimToken") UUID claimToken,
//            @Param("now") Instant now
//    );
//
//    /** PROCESSING -> COMPLETED. Clears every error and stamps dispatched_at. */
//    @Transactional
//    @Modifying
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET dispatch_status = 'COMPLETED',
//           dispatch_error = NULL,
//           last_error = NULL,
//           dispatched_at = :now,
//           claimed_at = NULL,
//           claim_token = NULL,
//           next_attempt_at = NULL,
//           updated_at = :now
//     WHERE id = :id
//       AND dispatch_status = 'PROCESSING'
//       AND claim_token = :claimToken
//    """, nativeQuery = true)
//    int markCompleted(
//            @Param("id") UUID id,
//            @Param("claimToken") UUID claimToken,
//            @Param("now") Instant now
//    );
//
//    /** PROCESSING -> PARTIALLY_FAILED or FAILED (attempts exhausted / permanent error). */
//    @Transactional
//    @Modifying
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET dispatch_status = :status,
//           dispatch_error = :error,
//           last_error = :error,
//           dispatched_at = :now,
//           claimed_at = NULL,
//           claim_token = NULL,
//           next_attempt_at = NULL,
//           updated_at = :now
//     WHERE id = :id
//       AND dispatch_status = 'PROCESSING'
//       AND claim_token = :claimToken
//    """, nativeQuery = true)
//    int markFinished(
//            @Param("id") UUID id,
//            @Param("claimToken") UUID claimToken,
//            @Param("status") String status,
//            @Param("error") String error,
//            @Param("now") Instant now
//    );
//
//    /** PROCESSING -> PENDING with a back-off, so the worker tries again later. */
//    @Transactional
//    @Modifying
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET dispatch_status = 'PENDING',
//           dispatch_error = :error,
//           last_error = :error,
//           next_attempt_at = :nextAttemptAt,
//           claimed_at = NULL,
//           claim_token = NULL,
//           updated_at = :now
//     WHERE id = :id
//       AND dispatch_status = 'PROCESSING'
//       AND claim_token = :claimToken
//    """, nativeQuery = true)
//    int requeueForRetry(
//            @Param("id") UUID id,
//            @Param("claimToken") UUID claimToken,
//            @Param("error") String error,
//            @Param("nextAttemptAt") Instant nextAttemptAt,
//            @Param("now") Instant now
//    );
//
//    // ------------------------------------------------------------------
//    // Crash recovery (lease expired: the worker died or hung)
//    // ------------------------------------------------------------------
//
//    @Transactional
//    @Modifying
//    @Query(value = """
//    UPDATE announcement_broadcasts
//       SET dispatch_status = 'PENDING',
//           claimed_at = NULL,
//           claim_token = NULL,
//           next_attempt_at = NULL,
//           dispatch_error = 'Worker stopped before finishing; re-queued automatically',
//           last_error = 'Worker stopped before finishing; re-queued automatically',
//           updated_at = :now
//     WHERE dispatch_status = 'PROCESSING'
//       AND claimed_at < :cutoff
//       AND attempt_count < :maxAttempts
//    """, nativeQuery = true)
//    int requeueExpired(
//            @Param("cutoff") Instant cutoff,
//            @Param("maxAttempts") int maxAttempts,
//            @Param("now") Instant now
//    );
//
//    /** Out of attempts: finish as PARTIALLY_FAILED if anything was sent, otherwise FAILED. */
//    @Transactional
//    @Modifying
//    @Query(value = """
//    UPDATE announcement_broadcasts b
//       SET dispatch_status = CASE
//                WHEN EXISTS (SELECT 1
//                               FROM announcement_broadcast_deliveries d
//                              WHERE d.broadcast_id = b.id
//                                AND d.status = 'SENT')
//                THEN 'PARTIALLY_FAILED'
//                ELSE 'FAILED'
//            END,
//           dispatch_error = 'Worker stopped repeatedly before finishing; gave up',
//           last_error = 'Worker stopped repeatedly before finishing; gave up',
//           dispatched_at = :now,
//           claimed_at = NULL,
//           claim_token = NULL,
//           next_attempt_at = NULL,
//           updated_at = :now
//     WHERE b.dispatch_status = 'PROCESSING'
//       AND b.claimed_at < :cutoff
//       AND b.attempt_count >= :maxAttempts
//    """, nativeQuery = true)
//    int failExpired(
//            @Param("cutoff") Instant cutoff,
//            @Param("maxAttempts") int maxAttempts,
//            @Param("now") Instant now
//    );
//}


package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * All state transitions used by the worker are single, guarded UPDATE
 * statements (guarded by status and claim_token) so that several application
 * instances can run the worker at once without stepping on each other.
 */
public interface AnnouncementBroadcastRepository
        extends JpaRepository<AnnouncementBroadcast, UUID> {

    // ------------------------------------------------------------------
    // Reads for the API
    // ------------------------------------------------------------------

    @Query("""
    SELECT b
    FROM AnnouncementBroadcast b
    WHERE b.organization.id = :organizationId
      AND (
          :branchId IS NULL
          OR b.branch IS NULL
          OR b.branch.id = :branchId
      )
    ORDER BY b.createdAt DESC
    """)
    Page<AnnouncementBroadcast> findVisibleBroadcasts(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            Pageable pageable
    );

    @Query("""
    SELECT b
    FROM AnnouncementBroadcast b
    WHERE b.organization.id = :organizationId
      AND b.dispatchStatus = :status
      AND (
          :branchId IS NULL
          OR b.branch IS NULL
          OR b.branch.id = :branchId
      )
    ORDER BY b.createdAt DESC
    """)
    Page<AnnouncementBroadcast> findVisibleBroadcastsByStatus(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("status") AnnouncementBroadcast.BroadcastStatus status,
            Pageable pageable
    );

    @Query("""
    SELECT b
    FROM AnnouncementBroadcast b
    WHERE b.id = :broadcastId
      AND b.organization.id = :organizationId
      AND (
          :branchId IS NULL
          OR b.branch IS NULL
          OR b.branch.id = :branchId
      )
    """)
    Optional<AnnouncementBroadcast> findVisibleBroadcast(
            @Param("broadcastId") UUID broadcastId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId
    );

    /** Everything the worker needs, loaded eagerly because the worker runs outside a session. */
    @Query("""
    SELECT b
    FROM AnnouncementBroadcast b
    JOIN FETCH b.organization
    LEFT JOIN FETCH b.branch
    JOIN FETCH b.createdBy
    WHERE b.id = :id
    """)
    Optional<AnnouncementBroadcast> findForDelivery(@Param("id") UUID id);

    @Query("SELECT b.attemptCount FROM AnnouncementBroadcast b WHERE b.id = :id")
    Optional<Integer> findAttemptCount(@Param("id") UUID id);

    // ------------------------------------------------------------------
    // User-driven transitions
    // ------------------------------------------------------------------

    /** Maps target queue state dynamically based on scheduling preferences. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
    UPDATE announcement_broadcasts
       SET dispatch_status = :targetStatus,
           attempt_count = 0,
           next_attempt_at = NULL,
           dispatch_error = NULL,
           last_error = NULL,
           dispatched_at = NULL,
           claim_token = NULL,
           claimed_at = NULL,
           updated_at = :now
     WHERE id = :id
       AND organization_id = :organizationId
       AND dispatch_status = 'DRAFT'
    """, nativeQuery = true)
    int queueDraftCustom(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId,
            @Param("targetStatus") String targetStatus, // "PENDING" or "SCHEDULED"
            @Param("now") Instant now
    );

    /**
     * FAILED / PARTIALLY_FAILED -> PENDING (manual retry). Deliveries that were
     * already SENT stay SENT, so only the failed ones are tried again.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
    UPDATE announcement_broadcasts
       SET dispatch_status = 'PENDING',
           attempt_count = 0,
           next_attempt_at = NULL,
           dispatched_at = NULL,
           claim_token = NULL,
           claimed_at = NULL,
           updated_at = :now
     WHERE id = :id
       AND organization_id = :organizationId
       AND dispatch_status IN ('FAILED', 'PARTIALLY_FAILED')
    """, nativeQuery = true)
    int requeueFinished(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId,
            @Param("now") Instant now
    );

    // ------------------------------------------------------------------
    // Worker transitions
    // ------------------------------------------------------------------

    /**
     * Atomically claims the next due PENDING or SCHEDULED broadcast (-> PROCESSING).
     * FOR UPDATE SKIP LOCKED lets several instances poll at once without collision.
     */
    @Transactional
    @Query(value = """
    UPDATE announcement_broadcasts
       SET dispatch_status = 'PROCESSING',
           claim_token = :claimToken,
           claimed_at = :now,
           attempt_count = attempt_count + 1,
           delivery_started_at = COALESCE(delivery_started_at, :now),
           next_attempt_at = NULL,
           updated_at = :now
     WHERE id = (
            SELECT id
              FROM announcement_broadcasts
             WHERE (dispatch_status = 'PENDING' AND (next_attempt_at IS NULL OR next_attempt_at <= :now))
                OR (dispatch_status = 'SCHEDULED' AND scheduled_for <= :now)
             ORDER BY COALESCE(next_attempt_at, scheduled_for, created_at)
             LIMIT 1
               FOR UPDATE SKIP LOCKED
       )
    RETURNING id
    """, nativeQuery = true)
    Optional<UUID> claimNextPending(
            @Param("claimToken") UUID claimToken,
            @Param("now") Instant now
    );

    /** Heartbeat: keeps the lease alive while a long broadcast is being delivered. */
    @Transactional
    @Modifying
    @Query(value = """
    UPDATE announcement_broadcasts
       SET claimed_at = :now,
           updated_at = :now
     WHERE id = :id
       AND dispatch_status = 'PROCESSING'
       AND claim_token = :claimToken
    """, nativeQuery = true)
    int renewClaim(
            @Param("id") UUID id,
            @Param("claimToken") UUID claimToken,
            @Param("now") Instant now
    );

    /** PROCESSING -> COMPLETED. Clears every error and stamps dispatched_at. */
    @Transactional
    @Modifying
    @Query(value = """
    UPDATE announcement_broadcasts
       SET dispatch_status = 'COMPLETED',
           dispatch_error = NULL,
           last_error = NULL,
           dispatched_at = :now,
           claimed_at = NULL,
           claim_token = NULL,
           next_attempt_at = NULL,
           updated_at = :now
     WHERE id = :id
       AND dispatch_status = 'PROCESSING'
       AND claim_token = :claimToken
    """, nativeQuery = true)
    int markCompleted(
            @Param("id") UUID id,
            @Param("claimToken") UUID claimToken,
            @Param("now") Instant now
    );

    /** PROCESSING -> PARTIALLY_FAILED or FAILED (attempts exhausted / permanent error). */
    @Transactional
    @Modifying
    @Query(value = """
    UPDATE announcement_broadcasts
       SET dispatch_status = :status,
           dispatch_error = :error,
           last_error = :error,
           dispatched_at = :now,
           claimed_at = NULL,
           claim_token = NULL,
           next_attempt_at = NULL,
           updated_at = :now
     WHERE id = :id
       AND dispatch_status = 'PROCESSING'
       AND claim_token = :claimToken
    """, nativeQuery = true)
    int markFinished(
            @Param("id") UUID id,
            @Param("claimToken") UUID claimToken,
            @Param("status") String status,
            @Param("error") String error,
            @Param("now") Instant now
    );

    /** PROCESSING -> PENDING with a back-off, so the worker tries again later. */
    @Transactional
    @Modifying
    @Query(value = """
    UPDATE announcement_broadcasts
       SET dispatch_status = 'PENDING',
           dispatch_error = :error,
           last_error = :error,
           next_attempt_at = :nextAttemptAt,
           claimed_at = NULL,
           claim_token = NULL,
           updated_at = :now
     WHERE id = :id
       AND dispatch_status = 'PROCESSING'
       AND claim_token = :claimToken
    """, nativeQuery = true)
    int requeueForRetry(
            @Param("id") UUID id,
            @Param("claimToken") UUID claimToken,
            @Param("error") String error,
            @Param("nextAttemptAt") Instant nextAttemptAt,
            @Param("now") Instant now
    );

    // ------------------------------------------------------------------
    // Crash recovery (lease expired: the worker died or hung)
    // ------------------------------------------------------------------

    @Transactional
    @Modifying
    @Query(value = """
    UPDATE announcement_broadcasts
       SET dispatch_status = 'PENDING',
           claimed_at = NULL,
           claim_token = NULL,
           next_attempt_at = NULL,
           dispatch_error = 'Worker stopped before finishing; re-queued automatically',
           last_error = 'Worker stopped before finishing; re-queued automatically',
           updated_at = :now
     WHERE dispatch_status = 'PROCESSING'
AND claimed_at < :cutoff
AND attempt_count < :maxAttempts
""", nativeQuery = true)
    int requeueExpired(
            @Param("cutoff") Instant cutoff,
            @Param("maxAttempts") int maxAttempts,
            @Param("now") Instant now
    );
    /** Out of attempts: finish as PARTIALLY_FAILED if anything was sent, otherwise FAILED. */
    @Transactional
    @Modifying
    @Query(value = """
UPDATE announcement_broadcasts b
SET dispatch_status = CASE
WHEN EXISTS (SELECT 1
FROM announcement_broadcast_deliveries d
WHERE d.broadcast_id = b.id
AND d.status = 'SENT')
THEN 'PARTIALLY_FAILED'
ELSE 'FAILED'
END,
dispatch_error = 'Worker stopped repeatedly before finishing; gave up',
last_error = 'Worker stopped repeatedly before finishing; gave up',
dispatched_at = :now,
claimed_at = NULL,
claim_token = NULL,
next_attempt_at = NULL,
updated_at = :now
WHERE b.dispatch_status = 'PROCESSING'
AND b.claimed_at < :cutoff
AND b.attempt_count >= :maxAttempts
""", nativeQuery = true)
    int failExpired(
            @Param("cutoff") Instant cutoff,
            @Param("maxAttempts") int maxAttempts,
            @Param("now") Instant now
    );
}