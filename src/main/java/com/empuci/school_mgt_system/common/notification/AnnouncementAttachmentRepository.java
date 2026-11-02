package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.AnnouncementAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface AnnouncementAttachmentRepository
        extends JpaRepository<AnnouncementAttachment, UUID> {

    List<AnnouncementAttachment> findAllByBroadcastIdOrderByCreatedAtAsc(UUID broadcastId);

    /** [id, fileName, contentType, sizeBytes] without loading the file bytes. */
    @Query("""
    SELECT a.id, a.fileName, a.contentType, a.sizeBytes
    FROM AnnouncementAttachment a
    WHERE a.broadcastId = :broadcastId
    ORDER BY a.createdAt ASC
    """)
    List<Object[]> findMetadata(@Param("broadcastId") UUID broadcastId);

    @Transactional
    @Modifying
    @Query("DELETE FROM AnnouncementAttachment a WHERE a.broadcastId = :broadcastId")
    int deleteAllForBroadcast(@Param("broadcastId") UUID broadcastId);
}
