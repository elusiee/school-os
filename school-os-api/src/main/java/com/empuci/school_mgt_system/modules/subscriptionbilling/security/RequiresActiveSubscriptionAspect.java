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

/** Enforces {@link RequiresActiveSubscription} before the annotated method runs. */
@Aspect
@Component
@RequiredArgsConstructor
public class RequiresActiveSubscriptionAspect {

    private final PlanEntitlementService entitlementService;

    @Around("@within(com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresActiveSubscription) "
            + "|| @annotation(com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresActiveSubscription)")
    public Object enforce(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        RequiresActiveSubscription annotation = method.getAnnotation(RequiresActiveSubscription.class);
        if (annotation == null) {
            annotation = method.getDeclaringClass().getAnnotation(RequiresActiveSubscription.class);
        }
        if (annotation == null) {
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
            if (annotation.skipWhenNoTenant()) {
                return joinPoint.proceed();
            }
            throw new IllegalStateException("Cannot resolve organisation for active-subscription gate");
        }

        entitlementService.assertSubscriptionUsable(organizationId);
        return joinPoint.proceed();
    }
}
