package com.empuci.school_mgt_system.common.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface InternalNotificationRepository
        extends JpaRepository<InternalNotificationEntity, UUID> {

    Optional<InternalNotificationEntity> findByOrganizationIdAndIdempotencyKey(
            UUID organizationId, String idempotencyKey);

    @Query("""
            SELECT n
            FROM InternalNotificationEntity n
            WHERE n.organization.id = :organizationId
              AND (
                    :branchId IS NULL
                    OR n.branch.id = :branchId
                    OR n.branch IS NULL
                  )
            ORDER BY n.createdAt DESC
            """)
    Page<InternalNotificationEntity> findByOrganizationIdAndBranchScope(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            Pageable pageable
    );

    @Query("""
            SELECT n
            FROM InternalNotificationEntity n
            WHERE n.organization.id = :organizationId
              AND (
                    :branchId IS NULL
                    OR n.branch.id = :branchId
                    OR n.branch IS NULL
                  )
              AND n.isRead = :isRead
              AND (
                    n.targetUser.id = :userId
                    OR (
                        n.targetUser IS NULL
                        AND n.targetPermission IS NULL
                        AND UPPER(n.targetRole) IN :targetRoles
                      )
                    OR (
                        n.targetUser IS NULL
                        AND n.targetRole IS NULL
                        AND n.targetPermission IN :targetPermissions
                      )
                    OR (
                        n.targetUser IS NULL
                        AND n.targetRole IS NULL
                        AND n.targetPermission IS NULL
                      )
                  )
            ORDER BY n.createdAt DESC
            """)
    Page<InternalNotificationEntity> findVisibleToUser(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("userId") UUID userId,
            @Param("targetRoles") Collection<String> targetRoles,
            @Param("targetPermissions") Collection<String> targetPermissions,
            @Param("isRead") Boolean isRead,
            Pageable pageable
    );

    @Query("""
            SELECT COUNT(n)
            FROM InternalNotificationEntity n
            WHERE n.organization.id = :organizationId
              AND (
                    :branchId IS NULL
                    OR n.branch.id = :branchId
                    OR n.branch IS NULL
                  )
              AND n.isRead = false
              AND (
                    n.targetUser.id = :userId
                    OR (
                        n.targetUser IS NULL
                        AND n.targetPermission IS NULL
                        AND UPPER(n.targetRole) IN :targetRoles
                      )
                    OR (
                        n.targetUser IS NULL
                        AND n.targetRole IS NULL
                        AND n.targetPermission IN :targetPermissions
                      )
                    OR (
                        n.targetUser IS NULL
                        AND n.targetRole IS NULL
                        AND n.targetPermission IS NULL
                      )
                  )
            """)
    long countUnreadVisibleToUser(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("userId") UUID userId,
            @Param("targetRoles") Collection<String> targetRoles,
            @Param("targetPermissions") Collection<String> targetPermissions
    );

    @Query("""
            SELECT n
            FROM InternalNotificationEntity n
            WHERE n.id = :notificationId
              AND n.organization.id = :organizationId
              AND (
                    :branchId IS NULL
                    OR n.branch.id = :branchId
                    OR n.branch IS NULL
                  )
              AND (
                    n.targetUser.id = :userId
                    OR (
                        n.targetUser IS NULL
                        AND n.targetPermission IS NULL
                        AND UPPER(n.targetRole) IN :targetRoles
                      )
                    OR (
                        n.targetUser IS NULL
                        AND n.targetRole IS NULL
                        AND n.targetPermission IN :targetPermissions
                      )
                    OR (
                        n.targetUser IS NULL
                        AND n.targetRole IS NULL
                        AND n.targetPermission IS NULL
                      )
                  )
            """)
    Optional<InternalNotificationEntity> findVisibleNotification(
            @Param("notificationId") UUID notificationId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("userId") UUID userId,
            @Param("targetRoles") Collection<String> targetRoles,
            @Param("targetPermissions") Collection<String> targetPermissions
    );
}
