package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery.DeliveryStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AnnouncementDeliveryRepository
        extends JpaRepository<AnnouncementDelivery, UUID> {

    boolean existsByBroadcastId(UUID broadcastId);

    long countByBroadcastIdAndStatus(UUID broadcastId, DeliveryStatus status);

    List<AnnouncementDelivery> findAllByBroadcastIdOrderByCreatedAtAsc(UUID broadcastId);

    /** Work list for a pass: everything that has not been delivered yet. */
    List<AnnouncementDelivery> findAllByBroadcastIdAndStatusNotOrderByCreatedAtAsc(
            UUID broadcastId,
            DeliveryStatus status
    );

    /** Rows of [broadcastId, status, count] for a page of broadcasts. */
    @Query("""
    SELECT d.broadcastId, d.status, COUNT(d)
    FROM AnnouncementDelivery d
    WHERE d.broadcastId IN :ids
    GROUP BY d.broadcastId, d.status
    """)
    List<Object[]> countByStatusForBroadcasts(@Param("ids") Collection<UUID> ids);

    /** Records the outcome of one attempt. Each call commits on its own. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
    UPDATE AnnouncementDelivery d
       SET d.status = :status,
           d.attemptCount = d.attemptCount + 1,
           d.lastError = :error,
           d.provider = :provider,
           d.sentAt = :sentAt,
           d.updatedAt = :now
     WHERE d.id = :id
    """)
    int recordAttempt(
            @Param("id") UUID id,
            @Param("status") DeliveryStatus status,
            @Param("error") String error,
            @Param("provider") String provider,
            @Param("sentAt") Instant sentAt,
            @Param("now") Instant now
    );
}
