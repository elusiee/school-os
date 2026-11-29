package com.empuci.school_mgt_system.modules.subscriptionbilling.security;

import com.empuci.school_mgt_system.common.exception.SubscriptionInactiveException;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequiresActiveSubscriptionAspectTest {

    @Mock private PlanEntitlementService entitlementService;
    @Mock private ProceedingJoinPoint joinPoint;
    @Mock private MethodSignature signature;
    @InjectMocks private RequiresActiveSubscriptionAspect aspect;

    private static class Subject {
        @RequiresActiveSubscription
        void gated() {}

        void open() {}
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    private void stubMethod(String name) throws Exception {
        when(joinPoint.getSignature()).thenReturn(signature);
        org.mockito.Mockito.lenient().when(joinPoint.getArgs()).thenReturn(new Object[0]);
        when(signature.getMethod()).thenReturn(Subject.class.getDeclaredMethod(name));
    }

    @Test
    void activeOrganizationProceeds() throws Throwable {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        stubMethod("gated");

        aspect.enforce(joinPoint);

        verify(entitlementService).assertSubscriptionUsable(orgId);
        verify(joinPoint).proceed();
    }

    @Test
    void inactiveSubscriptionBlocksCall() throws Throwable {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        stubMethod("gated");
        doThrow(new SubscriptionInactiveException("inactive"))
                .when(entitlementService).assertSubscriptionUsable(orgId);

        assertThrows(SubscriptionInactiveException.class, () -> aspect.enforce(joinPoint));
        verify(joinPoint, never()).proceed();
    }

    @Test
    void ungatedMethodProceedsWithoutCheck() throws Throwable {
        stubMethod("open");

        aspect.enforce(joinPoint);

        verify(entitlementService, never()).assertSubscriptionUsable(org.mockito.ArgumentMatchers.any());
        verify(joinPoint).proceed();
    }

    @Test
    void missingTenantIsRejected() throws Throwable {
        stubMethod("gated");

        assertThrows(IllegalStateException.class, () -> aspect.enforce(joinPoint));
        verify(joinPoint, never()).proceed();
    }
}
