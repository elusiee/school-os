package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.exception.PlanLimitExceededException;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.organization.dto.request.BranchCreateRequest;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.organization.service.OrganizationService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies that concurrent branch creation cannot exceed the configured plan limit. */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=10",
        "app.datasource.admin.hikari.maximum-pool-size=5"
})
@ActiveProfiles("dev")
class SubscriptionConcurrencyIntegrationTest {

    @Autowired private OrganizationService organizationService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private PlanResourceRepository planResourceRepository;
    @Autowired private PlanResourceAssignmentRepository assignmentRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private PlanEntitlementService entitlementService;

    private Organization organization;
    private Plan plan;
    private final String unique = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void setUp() {
        organization = organizationRepository.save(Organization.builder()
                .name("Concurrency School " + unique)
                .slug("concurrency-" + unique)
                .hasBranches(false)
                .build());
        branchRepository.save(Branch.builder()
                .organization(organization)
                .name("Main Campus")
                .code("MAIN")
                .timezone("UTC")
                .isDefault(true)
                .build());

        plan = planRepository.save(Plan.builder()
                .name("Concurrency " + unique)
                .code("CONC_" + unique.toUpperCase())
                .price(java.math.BigDecimal.ZERO)
                .currency("NGN")
                .billingInterval("MONTHLY")
                .isActive(true)
                .isPublic(false)
                .build());
        planResourceRepository.findByCode(PlanEntitlementService.MAX_BRANCHES).ifPresent(resource ->
                assignmentRepository.save(PlanResourceAssignment.builder()
                        .plan(plan)
                        .resource(resource)
                        .value("2")
                        .build()));
        subscriptionRepository.save(Subscription.builder()
                .organizationId(organization.getId())
                .plan(plan)
                .status("ACTIVE")
                .startDate(OffsetDateTime.now())
                .endDate(OffsetDateTime.now().plusMonths(1))
                .build());
        entitlementService.evict(organization.getId());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        subscriptionRepository.findByOrganizationId(organization.getId())
                .forEach(subscriptionRepository::delete);
        assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(plan.getId())
                .forEach(assignmentRepository::delete);
        planRepository.deleteById(plan.getId());
        branchRepository.findByOrganizationId(organization.getId())
                .forEach(branchRepository::delete);
        organizationRepository.deleteById(organization.getId());
        entitlementService.evict(organization.getId());
    }

    @Test
    void twoConcurrentBranchCreationsCannotExceedTheLimit() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Outcome> first = pool.submit(() -> createBranch("Annex A", "A" + unique, start));
            Future<Outcome> second = pool.submit(() -> createBranch("Annex B", "B" + unique, start));
            start.countDown();

            Outcome a = first.get();
            Outcome b = second.get();
            long successes = List.of(a, b).stream().filter(Outcome::success).count();
            long limitFailures = List.of(a, b).stream().filter(o -> o.error() instanceof PlanLimitExceededException).count();

            assertEquals(1, successes, "Exactly one branch should be created");
            assertEquals(1, limitFailures, "The second branch should be rejected by the plan limit");
        } finally {
            pool.shutdownNow();
        }
    }

    private Outcome createBranch(String name, String code, CountDownLatch start) {
        try {
            TenantContext.setOrganizationId(organization.getId());
            start.await();
            organizationService.createBranch(new BranchCreateRequest(name, null, "UTC", code));
            return new Outcome(true, null);
        } catch (Exception ex) {
            return new Outcome(false, ex);
        } finally {
            TenantContext.clear();
        }
    }

    private record Outcome(boolean success, Exception error) {}
}
