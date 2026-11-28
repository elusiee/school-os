package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    List<Subscription> findByOrganizationId(UUID organizationId);
    Optional<Subscription> findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(UUID organizationId, String status);

    Optional<Subscription> findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(
            UUID organizationId, Collection<String> statuses);

    boolean existsByOrganizationIdAndPlan_Code(UUID organizationId, String planCode);

    @Query("SELECT s.status, COUNT(s) FROM Subscription s GROUP BY s.status")
    List<Object[]> countByStatus();

    @Query("SELECT s.plan.id, s.plan.name, COUNT(s) FROM Subscription s GROUP BY s.plan.id, s.plan.name")
    List<Object[]> countByPlan();

    @Query("SELECT COUNT(s) FROM Subscription s WHERE s.status = 'TRIAL' "
            + "AND s.trialEndsAt >= :from AND s.trialEndsAt <= :to")
    long countTrialsEndingSoon(@Param("from") java.time.OffsetDateTime from,
                               @Param("to") java.time.OffsetDateTime to);
}
