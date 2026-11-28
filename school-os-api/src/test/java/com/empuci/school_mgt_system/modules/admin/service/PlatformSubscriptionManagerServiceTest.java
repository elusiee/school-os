package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformInstalmentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionInstalment;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlatformSubscriptionManagerServiceTest {

    @Mock private EntityManager adminEntityManager;
    @Mock private TypedQuery<Subscription> subscriptionQuery;
    @Mock private PlanEntitlementService planEntitlementService;
    @Mock private PlatformAuditLogService auditLogService;
    @Mock private SubscriptionInstalmentRepository instalmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @InjectMocks private PlatformSubscriptionManagerService service;

    private final UUID orgA = UUID.randomUUID();
    private final UUID orgB = UUID.randomUUID();
    private final UUID planA = UUID.randomUUID();
    private final UUID planB = UUID.randomUUID();

    @Test
    @SuppressWarnings("unchecked")
    void listFiltersByOrganizationPlanAndStatusAndKeepsTrialTaxonomy() {
        Subscription trial = subscription(orgA, planA, "TRIAL");
        Subscription active = subscription(orgA, planB, "ACTIVE");
        Subscription otherOrg = subscription(orgB, planA, "TRIAL");
        TypedQuery<Subscription> query = mock(TypedQuery.class);
        when(adminEntityManager.createQuery(anyString(), eq(Subscription.class))).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of(trial, active, otherOrg));

        List<PlatformSubscriptionResponse> result = service.getAllSubscriptions(orgA, planA, "trial");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).id()).isEqualTo(trial.getId());
        assertThat(result.get(0).status()).isEqualTo("TRIAL");
        assertThat(result.get(0).billingArrangement()).isEqualTo("FULL_UPFRONT");
        assertThat(result.get(0).instalmentCount()).isEqualTo(3);
        assertThat(result.get(0).trialStartedAt()).isEqualTo(trial.getTrialStartedAt());
    }

    @Test
    @SuppressWarnings("unchecked")
    void unsupportedFilterValuesReturnNoRows() {
        TypedQuery<Subscription> query = mock(TypedQuery.class);
        when(adminEntityManager.createQuery(anyString(), eq(Subscription.class))).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of(subscription(orgA, planA, "ACTIVE")));

        assertThat(service.getAllSubscriptions(orgA, planA, "SUSPENDED")).isEmpty();
        assertThat(service.getAllSubscriptions(orgA, planB, null)).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void organizationWithoutSubscriptionReturnsNullInsteadOfThrowing() {
        when(adminEntityManager.createQuery(anyString(), eq(Subscription.class))).thenReturn(subscriptionQuery);
        when(subscriptionQuery.setParameter("orgId", orgB)).thenReturn(subscriptionQuery);
        when(subscriptionQuery.setMaxResults(1)).thenReturn(subscriptionQuery);
        when(subscriptionQuery.getResultStream()).thenReturn(Stream.empty());

        assertThat(service.getSubscriptionByOrganizationId(orgB)).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void allowedTransitionsAreAppliedAndAudited() {
        Subscription trial = subscription(orgA, planA, "TRIAL");
        when(adminEntityManager.find(Subscription.class, trial.getId())).thenReturn(trial);
        UUID actor = UUID.randomUUID();

        service.updateSubscriptionStatus(trial.getId(), "active", actor);

        assertThat(trial.getStatus()).isEqualTo("ACTIVE");
        verify(auditLogService).record(eq(actor), eq(orgA), isNull(), eq("SUBSCRIPTION_ACTIVATED"),
                eq("SUBSCRIPTION"), eq(trial.getId()), anyString(), isNull(), isNull(), anyMap());

        Subscription suspended = subscription(orgA, planA, "SUSPENDED");
        when(adminEntityManager.find(Subscription.class, suspended.getId())).thenReturn(suspended);
        service.updateSubscriptionStatus(suspended.getId(), "ACTIVE", actor);
        assertThat(suspended.getStatus()).isEqualTo("ACTIVE");
        verify(auditLogService).record(eq(actor), eq(orgA), isNull(), eq("SUBSCRIPTION_RESUMED"),
                eq("SUBSCRIPTION"), eq(suspended.getId()), anyString(), isNull(), isNull(), anyMap());
    }

    @Test
    @SuppressWarnings("unchecked")
    void invalidTransitionsAreRejectedWithoutAuditAndWithoutStatusChange() {
        for (String current : List.of("CANCELLED", "EXPIRED", "ACTIVE")) {
            Subscription sub = subscription(orgA, planA, current);
            when(adminEntityManager.find(Subscription.class, sub.getId())).thenReturn(sub);
            String target = "ACTIVE".equals(current) ? "TRIAL" : "ACTIVE";

            assertThatThrownBy(() -> service.updateSubscriptionStatus(sub.getId(), target))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid subscription status transition");
            assertThat(sub.getStatus()).isEqualTo(current);
        }
        verifyNoInteractions(auditLogService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void manualExpireIsRejected() {
        Subscription sub = subscription(orgA, planA, "ACTIVE");
        when(adminEntityManager.find(Subscription.class, sub.getId())).thenReturn(sub);

        assertThatThrownBy(() -> service.updateSubscriptionStatus(sub.getId(), "EXPIRED"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(sub.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    @SuppressWarnings("unchecked")
    void provisioningExpiresPreviousActiveSubscriptionThroughAuditedPath() {
        UUID actor = UUID.randomUUID();
        Plan plan = Plan.builder().id(planA).name("Growth").code("GROWTH")
                .isActive(true).billingArrangement("FULL_UPFRONT").build();
        Subscription previous = subscription(orgA, planA, "ACTIVE");
        TypedQuery<Subscription> query = mock(TypedQuery.class);
        when(adminEntityManager.find(Plan.class, planA)).thenReturn(plan);
        when(adminEntityManager.createQuery(anyString(), eq(Subscription.class))).thenReturn(query);
        when(query.setParameter("orgId", orgA)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of(previous));

        service.createSubscription(
                new com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSubscriptionCreateRequest(
                        orgA, planA, 3), actor);

        assertThat(previous.getStatus()).isEqualTo("EXPIRED");
        assertThat(previous.getEndDate()).isNotNull();
        verify(adminEntityManager).merge(previous);
        verify(auditLogService).record(eq(actor), eq(orgA), isNull(),
                eq("SUBSCRIPTION_EXPIRED_ON_REPLACEMENT"), eq("SUBSCRIPTION"), eq(previous.getId()),
                anyString(), isNull(), isNull(), anyMap());
        verify(auditLogService).record(eq(actor), eq(orgA), isNull(),
                eq("SUBSCRIPTION_PROVISIONED"), eq("SUBSCRIPTION"), any(), anyString(),
                isNull(), isNull(), anyMap());
    }

    @Test
    @SuppressWarnings("unchecked")
    void provisioningWithoutPreviousSubscriptionDoesNotExpireAnything() {
        Plan plan = Plan.builder().id(planA).name("Growth").code("GROWTH").isActive(true).build();
        TypedQuery<Subscription> query = mock(TypedQuery.class);
        when(adminEntityManager.find(Plan.class, planA)).thenReturn(plan);
        when(adminEntityManager.createQuery(anyString(), eq(Subscription.class))).thenReturn(query);
        when(query.setParameter("orgId", orgA)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        service.createSubscription(
                new com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSubscriptionCreateRequest(
                        orgA, planA, 1), null);

        verify(adminEntityManager, never()).merge(any(Subscription.class));
        verify(auditLogService).record(isNull(), eq(orgA), isNull(), eq("SUBSCRIPTION_PROVISIONED"),
                eq("SUBSCRIPTION"), any(), anyString(), isNull(), isNull(), anyMap());
    }

    @Test
    @SuppressWarnings("unchecked")
    void provisioningRollsBackWhenLifecycleAuditFails() {
        Plan plan = Plan.builder().id(planA).name("Growth").code("GROWTH").isActive(true).build();
        Subscription previous = subscription(orgA, planA, "ACTIVE");
        TypedQuery<Subscription> query = mock(TypedQuery.class);
        when(adminEntityManager.find(Plan.class, planA)).thenReturn(plan);
        when(adminEntityManager.createQuery(anyString(), eq(Subscription.class))).thenReturn(query);
        when(query.setParameter("orgId", orgA)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of(previous));
        doThrow(new IllegalStateException("audit unavailable")).when(auditLogService)
                .record(any(), any(), any(), eq("SUBSCRIPTION_EXPIRED_ON_REPLACEMENT"),
                        anyString(), any(), anyString(), any(), any(), anyMap());

        assertThatThrownBy(() -> service.createSubscription(
                new com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSubscriptionCreateRequest(
                        orgA, planA, 1), null))
                .isInstanceOf(IllegalStateException.class);
        verify(adminEntityManager, never()).persist(any(Subscription.class));
    }

    @Test
    void instalmentListFiltersAndComputesOverdueFromPaymentStatus() {
        UUID subscriptionId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        Subscription subscription = subscription(orgA, planA, "ACTIVE");
        subscription.setId(subscriptionId);
        Payment payment = Payment.builder().id(paymentId).providerReference("ref-123").status("PENDING").build();
        SubscriptionInstalment overdue = SubscriptionInstalment.builder()
                .id(UUID.randomUUID()).subscription(subscription).payment(payment).sequence(2)
                .dueDate(OffsetDateTime.now().minusDays(3)).amount(BigDecimal.TEN).currency("NGN")
                .status("PENDING").build();
        SubscriptionInstalment future = SubscriptionInstalment.builder()
                .id(UUID.randomUUID()).subscription(subscription).sequence(3)
                .dueDate(OffsetDateTime.now().plusDays(3)).amount(BigDecimal.TEN).currency("NGN")
                .status("PENDING").build();
        when(instalmentRepository.search(eq(orgA), eq(subscriptionId), eq("PENDING"), any(OffsetDateTime.class), any(OffsetDateTime.class)))
                .thenReturn(List.of(overdue, future));
        when(instalmentRepository.search(eq(orgA), eq(subscriptionId), eq("PAID"), any(OffsetDateTime.class), any(OffsetDateTime.class)))
                .thenReturn(List.of());

        List<PlatformInstalmentResponse> result = service.getInstalments(
                orgA, subscriptionId, "pending", null, null);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).paymentReference()).isEqualTo("ref-123");
        assertThat(result.get(0).paymentStatus()).isEqualTo("PENDING");
        assertThat(result.get(0).overdue()).isTrue();
        assertThat(result.get(1).overdue()).isFalse();
        assertThat(result.get(0).organizationId()).isEqualTo(orgA);
        assertThat(service.getInstalments(orgA, subscriptionId, "PAID", null, null)).isEmpty();
        verify(instalmentRepository).search(eq(orgA), eq(subscriptionId), eq("PENDING"), any(OffsetDateTime.class), any(OffsetDateTime.class));
    }

    @Test
    void failedUnpaidInstalmentPastDueRemainsOverdueButPaidOneDoesNot() {
        UUID subscriptionId = UUID.randomUUID();
        Subscription subscription = subscription(orgA, planA, "ACTIVE");
        subscription.setId(subscriptionId);
        SubscriptionInstalment failedUnpaid = SubscriptionInstalment.builder()
                .id(UUID.randomUUID()).subscription(subscription).sequence(1)
                .dueDate(OffsetDateTime.now().minusDays(1)).status("FAILED").paidAt(null).build();
        SubscriptionInstalment paidPastDue = SubscriptionInstalment.builder()
                .id(UUID.randomUUID()).subscription(subscription).sequence(2)
                .dueDate(OffsetDateTime.now().minusDays(1)).status("PAID")
                .paidAt(OffsetDateTime.now()).build();
        when(instalmentRepository.search(isNull(), isNull(), eq(""), any(OffsetDateTime.class), any(OffsetDateTime.class)))
                .thenReturn(List.of(failedUnpaid, paidPastDue));

        List<PlatformInstalmentResponse> result = service.getInstalments(null, null, null, null, null);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).overdue()).isTrue();
        assertThat(result.get(1).overdue()).isFalse();
    }

    @Test
    void instalmentDetailThrowsForUnknownRecord() {
        when(instalmentRepository.findWithPaymentById(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getInstalmentById(UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");
    }

    private Subscription subscription(UUID organizationId, UUID planId, String status) {
        Plan plan = Plan.builder().id(planId).name("Pro").code("PRO").build();
        OffsetDateTime trialStart = OffsetDateTime.now().minusDays(1);
        return Subscription.builder()
                .id(UUID.randomUUID())
                .organizationId(organizationId)
                .plan(plan)
                .status(status)
                .startDate(trialStart)
                .trialStartedAt(trialStart)
                .billingArrangement("FULL_UPFRONT")
                .instalmentCount(3)
                .autoRenew(true)
                .build();
    }
}
