package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.SubscriptionCheckoutRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantSubscriptionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The tenant "current" read must mirror the lifecycle decision enforcement uses. */
class TenantSubscriptionServiceTest {

    private static final UUID ORG = UUID.randomUUID();
    private static final UUID SUB_ID = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();

    @Mock private PlanRepository planRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private PlanResourceRepository resourceRepository;
    @Mock private PlanEntitlementService entitlementService;
    @Mock private SubscriptionCheckoutService checkoutService;
    @Mock private SubscriptionPaymentProviderRegistry providerRegistry;
    @Mock private UserRepository userRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private AssetRepository assetRepository;
    @Mock private com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository organizationRepository;
    @Mock private com.empuci.school_mgt_system.common.portal.PortalUrlBuilder portalUrlBuilder;
    @Mock private SubscriptionBillingSettingsService settings;

    private TenantSubscriptionService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        service = new TenantSubscriptionService(
                planRepository, paymentRepository, resourceRepository, entitlementService,
                checkoutService, providerRegistry, userRepository, studentProfileRepository,
                branchRepository, assetRepository, organizationRepository, portalUrlBuilder, settings);
    }

    @Test
    void activeSubscriptionIsReturnedWithItsStatus() {
        OffsetDateTime start = OffsetDateTime.now().minusMonths(1);
        OffsetDateTime end = OffsetDateTime.now().plusMonths(11);
        when(entitlementService.currentSubscription(ORG)).thenReturn(subscription("ACTIVE", start, end, null, null));

        TenantSubscriptionResponse response = service.current(ORG).orElseThrow();

        assertEquals(SUB_ID, response.id());
        assertEquals("ACTIVE", response.status());
        assertEquals(PLAN_ID, response.planId());
        assertEquals("Pro", response.planName());
        assertEquals("PRO", response.planCode());
        assertEquals(start, response.startDate());
        assertEquals(end, response.endDate());
        assertTrue(response.active());
        assertNull(response.trialStartedAt());
        assertNull(response.trialEndsAt());
    }

    @Test
    void validTrialIsReturnedWithoutBeingRelabelledActive() {
        OffsetDateTime trialStart = OffsetDateTime.now().minusDays(3);
        OffsetDateTime trialEnd = OffsetDateTime.now().plusDays(27);
        when(entitlementService.currentSubscription(ORG))
                .thenReturn(subscription("TRIAL", trialStart, trialEnd, trialStart, trialEnd));

        TenantSubscriptionResponse response = service.current(ORG).orElseThrow();

        assertEquals("TRIAL", response.status());
        assertTrue(response.active());
        assertEquals(trialStart, response.trialStartedAt());
        assertEquals(trialEnd, response.trialEndsAt());
        assertEquals(trialStart, response.startDate());
        assertEquals(trialEnd, response.endDate());
    }

    @Test
    void organisationWithoutSubscriptionHasNoCurrentSubscription() {
        when(entitlementService.currentSubscription(ORG)).thenReturn(null);

        assertTrue(service.current(ORG).isEmpty());
    }

    @Test
    void expiredAndSuspendedSubscriptionsAreNotReturnedAsCurrent() {
        // The entitlement service is the single authority: it returns null for these states.
        when(entitlementService.currentSubscription(ORG)).thenReturn(null);

        assertTrue(service.current(ORG).isEmpty());
        verify(entitlementService).currentSubscription(ORG);
    }

    @Test
    void readIsScopedToTheAuthenticatedOrganisation() {
        UUID otherOrg = UUID.randomUUID();
        when(entitlementService.currentSubscription(otherOrg)).thenReturn(null);

        assertTrue(service.current(otherOrg).isEmpty());
        verify(entitlementService).currentSubscription(otherOrg);
        verify(entitlementService, never()).currentSubscription(ORG);
    }

    private Subscription subscription(String status, OffsetDateTime start, OffsetDateTime end,
                                      OffsetDateTime trialStart, OffsetDateTime trialEnd) {
        return Subscription.builder()
                .id(SUB_ID)
                .organizationId(ORG)
                .plan(Plan.builder().id(PLAN_ID).name("Pro").code("PRO").build())
                .status(status)
                .startDate(start)
                .endDate(end)
                .trialStartedAt(trialStart)
                .trialEndsAt(trialEnd)
                .build();
    }
}
