package com.empuci.school_mgt_system.common.controllers;

import com.empuci.school_mgt_system.config.CrawlerProperties;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseBody;

@RestController
public class RobotsController {

    private final CrawlerProperties properties;

    public RobotsController(CrawlerProperties properties) {
        this.properties = properties;
    }

    @GetMapping(
            value = "/robots.txt",
            produces = MediaType.TEXT_PLAIN_VALUE
    )
    public String robots() {
        if (!properties.enabled()) {
            return "User-agent: *\nDisallow: /\n";
        }

        StringBuilder result = new StringBuilder();

        if (properties.disallowAllByDefault()) {
            result.append("User-agent: *\n")
                    .append("Disallow: /\n\n");
        }

        for (String agent : properties.allowedUserAgents()) {
            if (agent == null || !agent.matches("[A-Za-z0-9_-]+")) {
                continue;
            }

            result.append("User-agent: ")
                    .append(agent)
                    .append("\nAllow: /\n\n");
        }

        return result.toString();
    }
}