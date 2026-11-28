package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionInstalment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface SubscriptionInstalmentRepository extends JpaRepository<SubscriptionInstalment, UUID> {

    List<SubscriptionInstalment> findBySubscriptionIdOrderBySequenceAsc(UUID subscriptionId);

    List<SubscriptionInstalment> findByStatusAndDueDateBefore(String status, OffsetDateTime dueDate);

    // Optional values are supplied as typed sentinels by the service, so PostgreSQL
    // never has to infer a type from an untyped NULL bind parameter.
    @Query("SELECT i FROM SubscriptionInstalment i LEFT JOIN FETCH i.payment "
            + "WHERE (:organizationId IS NULL OR i.subscription.organizationId = :organizationId) "
            + "AND (:subscriptionId IS NULL OR i.subscription.id = :subscriptionId) "
            + "AND (:status = '' OR i.status = :status) "
            + "AND i.dueDate >= :dueFrom AND i.dueDate <= :dueTo")
    List<SubscriptionInstalment> search(@Param("organizationId") UUID organizationId,
                                        @Param("subscriptionId") UUID subscriptionId,
                                        @Param("status") String status,
                                        @Param("dueFrom") OffsetDateTime dueFrom,
                                        @Param("dueTo") OffsetDateTime dueTo);

    @Query("SELECT COUNT(i) FROM SubscriptionInstalment i "
            + "WHERE i.dueDate < :now AND i.paidAt IS NULL AND i.status IN ('PENDING', 'FAILED')")
    long countUnpaidOverdue(@Param("now") OffsetDateTime now);

    @Query("SELECT i FROM SubscriptionInstalment i LEFT JOIN FETCH i.payment WHERE i.id = :id")
    java.util.Optional<SubscriptionInstalment> findWithPaymentById(@Param("id") UUID id);
}
