package com.empuci.school_mgt_system.security.ratelimit;

import java.time.Duration;
import java.util.List;

public interface RateLimitBucketStore {

    record Bucket(
            String key,
            int limit,
            Duration window
    ) {
    }

    record Decision(
            boolean allowed,
            long retryAfterSeconds
    ) {
    }

    /**
     * Checks every bucket atomically.
     *
     * If any applicable bucket has exceeded its limit,
     * none of the buckets should be incremented.
     */
    Decision consume(List<Bucket> buckets);
}