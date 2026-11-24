package com.empuci.school_mgt_system.security.ratelimit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitConfiguration {

    @Bean
    public ClientIpResolver clientIpResolver(
            RateLimitProperties properties) {

        return new ClientIpResolver(properties);
    }

    @Bean
    @ConditionalOnMissingBean(IpLocationResolver.class)
    public IpLocationResolver noOpIpLocationResolver() {

        return new NoOpIpLocationResolver();
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "app.ratelimiter",
            name = "storage",
            havingValue = "in-memory",
            matchIfMissing = true
    )
    public RateLimitBucketStore inMemoryRateLimitBucketStore(
            RateLimitProperties properties) {

        return new InMemoryRateLimitBucketStore(
                properties.getMaxTrackedKeys()
        );
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "app.ratelimiter",
            name = "storage",
            havingValue = "redis"
    )
    public RateLimitBucketStore redisRateLimitBucketStore(
            StringRedisTemplate redis) {

        return new RedisRateLimitBucketStore(redis);
    }
}