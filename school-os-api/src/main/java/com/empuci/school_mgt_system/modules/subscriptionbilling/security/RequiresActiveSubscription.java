package com.empuci.school_mgt_system.modules.subscriptionbilling.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Requires the caller's organization to have a usable subscription, without
 * applying per-feature plan flags. Unlike {@link RequiresEntitlement}, an
 * active subscription entitles every user of that organization.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresActiveSubscription {

    String displayName() default "payment settings";

    /** Internal tasks with no tenant context are handled by explicit service checks. */
    boolean skipWhenNoTenant() default false;
}
