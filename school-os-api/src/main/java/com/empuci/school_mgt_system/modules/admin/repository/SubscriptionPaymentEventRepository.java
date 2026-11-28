package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionPaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubscriptionPaymentEventRepository extends JpaRepository<SubscriptionPaymentEvent, UUID> {
    Optional<SubscriptionPaymentEvent> findByProviderAndProviderReference(String provider, String reference);

    List<SubscriptionPaymentEvent> findByProviderAndProviderReferenceOrderByCreatedAtDesc(
            String provider, String reference);
}
