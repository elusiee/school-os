package com.empuci.school_mgt_system.modules.subscriptionbilling.security;

import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Applies subscription FLAG checks at the application boundary.
 *
 * <p>The organisation is always resolved from the trusted tenant context for
 * request-driven work. For scheduled or async methods invoked with an explicit
 * organisation id, the first UUID argument is used. If neither is available the
 * annotation's {@code skipWhenNoTenant} policy applies; platform control-plane
 * methods are never annotated.</p>
 */
@Aspect
@Component
@RequiredArgsConstructor
public class SubscriptionEntitlementAspect {

    private final PlanEntitlementService entitlementService;

    @Around("@within(com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement) "
            + "|| @annotation(com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement)")
    public Object enforce(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        RequiresEntitlement entitlement = method.getAnnotation(RequiresEntitlement.class);
        if (entitlement == null) {
            entitlement = method.getDeclaringClass().getAnnotation(RequiresEntitlement.class);
        }
        if (entitlement == null) {
            return joinPoint.proceed();
        }

        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            for (Object argument : joinPoint.getArgs()) {
                if (argument instanceof UUID uuid) {
                    organizationId = uuid;
                    break;
                }
            }
        }
        if (organizationId == null) {
            if (entitlement.skipWhenNoTenant()) {
                return joinPoint.proceed();
            }
            throw new IllegalStateException("Cannot resolve organisation for entitlement " + entitlement.code());
        }

        String display = entitlement.displayName().isBlank() ? entitlement.code() : entitlement.displayName();
        entitlementService.assertFeatureAllowed(organizationId, entitlement.code(), display);
        return joinPoint.proceed();
    }
}
