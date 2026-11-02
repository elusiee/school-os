package com.empuci.school_mgt_system.security.ratelimit;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

public class RedisRateLimitBucketStore
        implements RateLimitBucketStore {

    /*
     * All keys use the same Redis Cluster hash tag so the multi-key
     * Lua script also works with Redis Cluster.
     */
    private static final DefaultRedisScript<List> SCRIPT =
            new DefaultRedisScript<>("""
                local retry = 0

                -- First pass: check every bucket.
                for i, key in ipairs(KEYS) do
                    local limit = tonumber(ARGV[(i - 1) * 2 + 1])
                    local ttl = redis.call('PTTL', key)
                    local count = tonumber(redis.call('GET', key) or '0')

                    if ttl <= 0 then
                        count = 0
                    end

                    if count >= limit then
                        local remaining = math.max(1, math.ceil(ttl / 1000))
                        if remaining > retry then
                            retry = remaining
                        end
                    end
                end

                -- Do not increment any bucket if one is over limit.
                if retry > 0 then
                    return {0, retry}
                end

                -- Second pass: consume all buckets.
                for i, key in ipairs(KEYS) do
                    local window_ms = tonumber(ARGV[(i - 1) * 2 + 2])
                    local ttl = redis.call('PTTL', key)

                    if ttl <= 0 then
                        redis.call('SET', key, 1, 'PX', window_ms)
                    else
                        redis.call('INCR', key)
                    end
                end

                return {1, 0}
                """, List.class);

    private final StringRedisTemplate redis;

    public RedisRateLimitBucketStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Decision consume(List<Bucket> buckets) {

        List<String> keys = new ArrayList<>();
        List<String> args = new ArrayList<>();

        for (Bucket bucket : buckets) {

            if (bucket.limit() <= 0
                    || bucket.window() == null
                    || bucket.window().isZero()
                    || bucket.window().isNegative()) {
                continue;
            }

            long windowMs = Math.max(
                    1000,
                    bucket.window().toMillis()
            );

            // Hash identities so account IDs, IPs and device IDs
            // are not stored in readable form in Redis keys.
            keys.add("school:ratelimit:{ratelimit}:" + sha256(bucket.key()));

            args.add(Integer.toString(bucket.limit()));
            args.add(Long.toString(windowMs));
        }

        if (keys.isEmpty()) {
            return new Decision(true, 0);
        }

        List<?> result = redis.execute(
                SCRIPT,
                keys,
                args.toArray()
        );

        if (result == null || result.size() < 2) {
            throw new IllegalStateException(
                    "Redis returned no rate-limit decision"
            );
        }

        boolean allowed =
                ((Number) result.get(0)).longValue() == 1;

        long retryAfter =
                ((Number) result.get(1)).longValue();

        return new Decision(allowed, retryAfter);
    }

    private String sha256(String value) {

        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    value.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "SHA-256 is unavailable",
                    e
            );
        }
    }
}