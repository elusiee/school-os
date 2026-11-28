package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findByOrganizationId(UUID organizationId);
    Optional<Payment> findByProviderReference(String providerReference);
    Optional<Payment> findByProviderAndProviderReference(String provider, String providerReference);

    @Query("SELECT p.currency, COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.status = 'SUCCESS' GROUP BY p.currency")
    List<Object[]> sumSuccessfulByCurrency();

    @Query("SELECT COUNT(p) FROM Payment p WHERE p.status = :status")
    long countByStatus(@Param("status") String status);
}
