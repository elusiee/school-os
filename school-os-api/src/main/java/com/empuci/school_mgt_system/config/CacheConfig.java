package com.empuci.school_mgt_system.config;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Duration;

@Configuration
@EnableCaching
@EnableScheduling
public class CacheConfig {

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();

        // --- existing caches ---
        cacheManager.registerCustomCache("users",
                Caffeine.newBuilder().maximumSize(50_000).expireAfterWrite(Duration.ofMinutes(5)).build());
        cacheManager.registerCustomCache("organizations",
                Caffeine.newBuilder().maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(5)).build());
        cacheManager.registerCustomCache("branches",
                Caffeine.newBuilder().maximumSize(20_000).expireAfterWrite(Duration.ofMinutes(5)).build());
        cacheManager.registerCustomCache("academic-sessions",
                Caffeine.newBuilder().maximumSize(5_000).expireAfterWrite(Duration.ofMinutes(15)).build());
        cacheManager.registerCustomCache("idempotency",
                Caffeine.newBuilder().maximumSize(100_000).expireAfterWrite(Duration.ofHours(24)).build());

        // --- new: feature flags ---
        // One entry per flag (dozens, not thousands), 30s TTL is the safety net
        // for direct-DB edits and crash recovery. Normal propagation is instant
        // via @CacheEvict on update.
        cacheManager.registerCustomCache("featureFlags",
                Caffeine.newBuilder().maximumSize(200).expireAfterWrite(Duration.ofSeconds(30)).build());

        // --- new: reCAPTCHA config ---
        // Single entry keyed "cfg". Must expire at the same cadence as featureFlags
        // because the flag's `enabled` state is embedded in this config.
        cacheManager.registerCustomCache("recaptchaConfig",
                Caffeine.newBuilder().maximumSize(10).expireAfterWrite(Duration.ofSeconds(30)).build());

        // --- new: global platform theme --- single cached entry, evicted on admin update
        cacheManager.registerCustomCache("platformTheme",
                Caffeine.newBuilder().maximumSize(10).expireAfterWrite(Duration.ofMinutes(5)).build());

        // --- new: global platform preloader --- single cached entry, evicted on admin update
        cacheManager.registerCustomCache("platformPreloader",
                Caffeine.newBuilder().maximumSize(10).expireAfterWrite(Duration.ofMinutes(5)).build());

        // --- new: public per-school preloader summary --- keyed by normalized slug, evicted on org settings save
        cacheManager.registerCustomCache("schoolPreloaderBySlug",
                Caffeine.newBuilder().maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(5)).build());

        // Plan resources are read from the admin DB on tenant writes, so keep the
        // cross-DB hop short and evict on plan/subscription changes.
        cacheManager.registerCustomCache("planEntitlements",
                Caffeine.newBuilder().maximumSize(5_000).expireAfterWrite(Duration.ofSeconds(30)).build());

        // Subscription gateway keys are read from platform settings on every payment call.
        cacheManager.registerCustomCache("subscriptionBillingSettings",
                Caffeine.newBuilder().maximumSize(100).expireAfterWrite(Duration.ofSeconds(30)).build());

        return cacheManager;
    }
}