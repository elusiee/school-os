package com.empuci.school_mgt_system.security.ratelimit;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class InMemoryRateLimitBucketStore
        implements RateLimitBucketStore {

    private record Counter(long windowStartMillis, int count) {
    }

    private final Map<String, Counter> counters = new HashMap<>();
    private final int maxKeys;
    private final Clock clock;

    public InMemoryRateLimitBucketStore(int maxKeys) {
        this(maxKeys, Clock.systemUTC());
    }

    InMemoryRateLimitBucketStore(int maxKeys, Clock clock) {
        this.maxKeys = Math.max(100, maxKeys);
        this.clock = clock;
    }

    @Override
    public synchronized Decision consume(List<Bucket> buckets) {

        long now = clock.millis();
        purgeExpired(now);

        long retryAfter = 0;

        // First pass: check all buckets without incrementing anything.
        for (Bucket bucket : buckets) {

            if (!isValid(bucket)) {
                continue;
            }

            long windowMs = Math.max(1000, bucket.window().toMillis());

            Counter current = counters.get(bucket.key());

            long start = current == null
                    || now - current.windowStartMillis() >= windowMs
                    ? now
                    : current.windowStartMillis();

            int count = current == null
                    || start != current.windowStartMillis()
                    ? 0
                    : current.count();

            if (count >= bucket.limit()) {
                long remainingMs = start + windowMs - now;

                long retrySeconds = Math.max(
                        1,
                        (remainingMs + 999) / 1000
                );

                retryAfter = Math.max(retryAfter, retrySeconds);
            }
        }

        if (retryAfter > 0) {
            return new Decision(false, retryAfter);
        }

        // Second pass: increment all applicable buckets.
        for (Bucket bucket : buckets) {

            if (!isValid(bucket)) {
                continue;
            }

            long windowMs = Math.max(1000, bucket.window().toMillis());

            Counter current = counters.get(bucket.key());

            long start = current == null
                    || now - current.windowStartMillis() >= windowMs
                    ? now
                    : current.windowStartMillis();

            int count = current == null
                    || start != current.windowStartMillis()
                    ? 0
                    : current.count();

            if (!counters.containsKey(bucket.key())
                    && counters.size() >= maxKeys) {
                evictOldest();
            }

            counters.put(
                    bucket.key(),
                    new Counter(start, count + 1)
            );
        }

        return new Decision(true, 0);
    }

    private boolean isValid(Bucket bucket) {
        return bucket.limit() > 0
                && bucket.window() != null
                && !bucket.window().isZero()
                && !bucket.window().isNegative();
    }

    private void purgeExpired(long now) {
        counters.entrySet().removeIf(entry ->
                now - entry.getValue().windowStartMillis() > 3_600_000L
        );
    }

    private void evictOldest() {

        String oldestKey = counters.entrySet()
                .stream()
                .min((a, b) -> Long.compare(
                        a.getValue().windowStartMillis(),
                        b.getValue().windowStartMillis()
                ))
                .map(Map.Entry::getKey)
                .orElse(null);

        if (oldestKey != null) {
            counters.remove(oldestKey);
        }
    }
}