package com.empuci.school_mgt_system.common.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface InternalNotificationRepository extends JpaRepository<InternalNotificationEntity, UUID> {
    @Query("select n from InternalNotificationEntity n where n.organization.id = :organizationId and (:branchId is null or n.branch.id = :branchId or n.branch is null) order by n.createdAt desc")
    Page<InternalNotificationEntity> findByOrganizationIdAndBranchScope(
            @Param("organizationId") UUID organizationId, @Param("branchId") UUID branchId, Pageable pageable);

    @Query("""
            SELECT n
            FROM InternalNotificationEntity n
            WHERE n.organization.id = :organizationId
              AND (n.branch.id = :branchId OR n.branch IS NULL)
              AND n.isRead = :isRead
              AND (
                    n.targetUser.id = :userId
                    OR (n.targetUser IS NULL AND UPPER(n.targetRole) IN :targetRoles)
                  )
            """)
    Page<InternalNotificationEntity> findVisibleToUser(
            @Param("organizationId") UUID organizationId,
            UUID branchId,
            @Param("userId") UUID userId,
            @Param("targetRoles") java.util.Collection<String> targetRoles,
            @Param("isRead") Boolean isRead,
            Pageable pageable
    );

    @Query("""
            SELECT n
            FROM InternalNotificationEntity n
            WHERE n.id = :notificationId
              AND n.organization.id = :organizationId
              AND (n.branch.id = :branchId OR n.branch IS NULL)
              AND (
                    n.targetUser.id = :userId
                    OR (n.targetUser IS NULL AND UPPER(n.targetRole) IN :targetRoles)
                  )
            """)
    java.util.Optional<InternalNotificationEntity> findVisibleNotification(
            @Param("notificationId") UUID notificationId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("userId") UUID userId,
            @Param("targetRoles") java.util.Collection<String> targetRoles
    );
}
