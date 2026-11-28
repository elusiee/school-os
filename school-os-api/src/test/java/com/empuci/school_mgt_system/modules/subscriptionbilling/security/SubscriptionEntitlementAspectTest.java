package com.empuci.school_mgt_system.modules.subscriptionbilling.security;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubscriptionEntitlementAspectTest {

    @RequiresEntitlement(code = "attendance", displayName = "attendance")
    void annotatedMethod() {
    }

    void plainMethod() {
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void blocksAnnotatedOperationWhenFeatureIsNotEntitled() throws Throwable {
        UUID org = UUID.randomUUID();
        TenantContext.setOrganizationId(org);
        PlanEntitlementService entitlements = mock(PlanEntitlementService.class);
        doThrow(new FeatureNotEntitledException("attendance", "denied"))
                .when(entitlements).assertFeatureAllowed(org, "attendance", "attendance");
        SubscriptionEntitlementAspect aspect = new SubscriptionEntitlementAspect(entitlements);
        ProceedingJoinPoint joinPoint = joinPoint("annotatedMethod");

        assertThrows(FeatureNotEntitledException.class, () -> aspect.enforce(joinPoint));
        verify(joinPoint, never()).proceed();
    }

    @Test
    void proceedsWhenFeatureIsEntitled() throws Throwable {
        UUID org = UUID.randomUUID();
        TenantContext.setOrganizationId(org);
        PlanEntitlementService entitlements = mock(PlanEntitlementService.class);
        SubscriptionEntitlementAspect aspect = new SubscriptionEntitlementAspect(entitlements);
        ProceedingJoinPoint joinPoint = joinPoint("annotatedMethod");

        aspect.enforce(joinPoint);

        verify(entitlements).assertFeatureAllowed(org, "attendance", "attendance");
        verify(joinPoint).proceed();
    }

    @Test
    void usesFirstUuidArgumentWhenNoTenantContext() throws Throwable {
        UUID org = UUID.randomUUID();
        PlanEntitlementService entitlements = mock(PlanEntitlementService.class);
        SubscriptionEntitlementAspect aspect = new SubscriptionEntitlementAspect(entitlements);
        ProceedingJoinPoint joinPoint = joinPoint("annotatedMethod", org);

        aspect.enforce(joinPoint);

        verify(entitlements).assertFeatureAllowed(org, "attendance", "attendance");
    }

    @Test
    void plainMethodsProceedWithoutEntitlementCheck() throws Throwable {
        PlanEntitlementService entitlements = mock(PlanEntitlementService.class);
        SubscriptionEntitlementAspect aspect = new SubscriptionEntitlementAspect(entitlements);
        ProceedingJoinPoint joinPoint = joinPoint("plainMethod");

        aspect.enforce(joinPoint);

        verifyNoInteractions(entitlements);
        verify(joinPoint).proceed();
    }

    private ProceedingJoinPoint joinPoint(String name, Object... args) throws Exception {
        Method method = getClass().getDeclaredMethod(name);
        MethodSignature signature = Mockito.mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(args);
        return joinPoint;
    }
}
