package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.AdminNotificationEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface AdminNotificationRepository extends JpaRepository<AdminNotificationEntity, UUID> {

    Page<AdminNotificationEntity> findByTargetAdminIdAndIsReadOrderByCreatedAtDesc(
            UUID targetAdminId,
            Boolean isRead,
            Pageable pageable
    );

    @Query("""
            SELECT COUNT(n)
            FROM AdminNotificationEntity n
            WHERE n.targetAdmin.id = :adminId
              AND n.isRead = false
            """)
    long countUnread(@Param("adminId") UUID adminId);

    Optional<AdminNotificationEntity> findByIdAndTargetAdminId(UUID id, UUID targetAdminId);

    @Modifying
    @Query("""
            UPDATE AdminNotificationEntity n
            SET n.isRead = true
            WHERE n.targetAdmin.id = :adminId
              AND n.isRead = false
            """)
    int markAllAsRead(@Param("adminId") UUID adminId);
}
