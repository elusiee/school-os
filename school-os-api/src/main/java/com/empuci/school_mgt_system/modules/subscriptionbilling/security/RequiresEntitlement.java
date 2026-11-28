package com.empuci.school_mgt_system.modules.subscriptionbilling.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares that the annotated controller or service method requires a plan FLAG
 * entitlement in addition to the caller's RBAC permission. Enforcement is applied
 * by {@link SubscriptionEntitlementAspect}, so the check is not duplicated in
 * every controller or service.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresEntitlement {

    String code();

    String displayName() default "";

    /** Internal tasks with no tenant context are handled by explicit service checks. */
    boolean skipWhenNoTenant() default true;
}
