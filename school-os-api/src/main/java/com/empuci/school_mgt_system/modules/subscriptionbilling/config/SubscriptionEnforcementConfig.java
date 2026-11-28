package com.empuci.school_mgt_system.modules.subscriptionbilling.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

/** Enables the single subscription-entitlement aspect used across controllers and services. */
@Configuration
@EnableAspectJAutoProxy(proxyTargetClass = true)
public class SubscriptionEnforcementConfig {
}
