package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findByOrganizationId(UUID organizationId);
    Optional<Payment> findByProviderReference(String providerReference);
    Optional<Payment> findByProviderAndProviderReference(String provider, String providerReference);
}
