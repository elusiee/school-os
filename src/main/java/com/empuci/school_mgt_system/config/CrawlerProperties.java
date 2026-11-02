package com.empuci.school_mgt_system.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app.crawling")
public record CrawlerProperties(
        boolean enabled,
        List<String> allowedUserAgents,
        boolean disallowAllByDefault
) {
    public CrawlerProperties {
        allowedUserAgents = allowedUserAgents == null
                ? List.of()
                : List.copyOf(allowedUserAgents);
    }
}