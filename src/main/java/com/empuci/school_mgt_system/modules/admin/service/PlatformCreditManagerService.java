package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformCreditTopUpRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformCreditWalletResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformCreditManagerService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformCreditWalletResponse> getAllCreditWallets() {
        List<Subscription> subscriptions = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan", Subscription.class)
                .getResultList();

        List<PlatformCreditWalletResponse> wallets = new ArrayList<>();
        for (Subscription sub : subscriptions) {
            wallets.add(new PlatformCreditWalletResponse(
                    sub.getOrganizationId(),
                    sub.getPlan().getAiCredits() != null ? sub.getPlan().getAiCredits() : 0,
                    sub.getUpdatedAt()
            ));
        }
        return wallets;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformCreditWalletResponse getWalletByOrganizationId(UUID organizationId) {
        // Fixed: Swapped FETCH JOIN to JOIN FETCH to satisfy the JPQL parser criteria rules
        Subscription sub = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan WHERE s.organizationId = :orgId", Subscription.class)
                .setParameter("orgId", organizationId)
                .getSingleResult();

        return new PlatformCreditWalletResponse(
                sub.getOrganizationId(),
                sub.getPlan().getAiCredits() != null ? sub.getPlan().getAiCredits() : 0,
                sub.getUpdatedAt()
        );
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformCreditWalletResponse topUpCredits(UUID organizationId, PlatformCreditTopUpRequest request) {
        Subscription sub = adminEntityManager.createQuery(
                        "SELECT s FROM Subscription s JOIN FETCH s.plan WHERE s.organizationId = :orgId", Subscription.class)
                .setParameter("orgId", organizationId)
                .getSingleResult();

        Plan currentPlan = sub.getPlan();
        int currentCredits = currentPlan.getAiCredits() != null ? currentPlan.getAiCredits() : 0;

        currentPlan.setAiCredits(currentCredits + request.credits());
        currentPlan.setUpdatedAt(OffsetDateTime.now());

        adminEntityManager.merge(currentPlan);

        String originalMetadata = sub.getExternalSubscriptionId() == null ? "" : sub.getExternalSubscriptionId();
        sub.setExternalSubscriptionId(originalMetadata + "[TopUp: +" + request.credits() + " credits. Reason: " + request.reason() + "]");
        sub.setUpdatedAt(OffsetDateTime.now());
        adminEntityManager.merge(sub);

        return new PlatformCreditWalletResponse(organizationId, currentPlan.getAiCredits(), sub.getUpdatedAt());
    }
}
