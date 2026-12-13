package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageDto;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Slf4j
@Component
public class CmsPublishedPageCache {

    private final Cache<String, CmsPageDto> cache;

    public CmsPublishedPageCache() {
        this.cache = Caffeine.newBuilder()
                .maximumSize(1000)
                .expireAfterWrite(Duration.ofMinutes(30))
                .build();
    }

    public Optional<CmsPageDto> get(String slug) {
        return Optional.ofNullable(cache.getIfPresent(slug));
    }

    public void put(String slug, CmsPageDto dto) {
        cache.put(slug, dto);
    }

    public void evict(String slug) {
        cache.invalidate(slug);
        log.debug("Evicted cached page: {}", slug);
    }

    public void evictAll() {
        cache.invalidateAll();
        log.debug("Evicted all cached pages");
    }
}