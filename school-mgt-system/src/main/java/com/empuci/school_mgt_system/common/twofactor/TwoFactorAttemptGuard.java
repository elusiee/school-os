package com.empuci.school_mgt_system.common.twofactor;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

/**
 * Per-account/IP brute-force guard for 2FA operations.
 *
 * <p>This complements the global request rate limiter: the global limiter
 * protects the HTTP surface, while this guard limits repeated wrong second
 * factors even when an attacker spreads requests over time.
 */
@Component
public class TwoFactorAttemptGuard {

    private final TwoFactorProperties properties;
    private final Cache<String, Integer> failures;

    public TwoFactorAttemptGuard(TwoFactorProperties properties) {
        this.properties = properties;
        this.failures = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(Math.max(1, properties.getAttemptWindowSeconds())))
                .maximumSize(50_000)
                .build();
    }

    public void checkAllowed(String key) {
        Integer count = failures.getIfPresent(key);
        if (count != null && count >= Math.max(1, properties.getMaxAttempts())) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many attempts. Try again later.");
        }
    }

    public void recordFailure(String key) {
        failures.asMap().merge(key, 1, Integer::sum);
    }

    public void clear(String key) {
        failures.invalidate(key);
    }
}
