package com.empuci.school_mgt_system.config;

import io.sentry.Sentry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Logs Sentry startup state without exposing secrets (DSN never logged).
 */
@Slf4j
@Component
public class SentryStartupLogger {

    @Value("${sentry.dsn:}")
    private String sentryDsn;

    @Value("${sentry.environment:}")
    private String sentryEnvironment;

    @Value("${sentry.release:}")
    private String sentryRelease;

    @EventListener(ApplicationReadyEvent.class)
    public void logSentryStatus() {
        boolean enabled = Sentry.isEnabled();
        boolean dsnConfigured = sentryDsn != null && !sentryDsn.isBlank();
        log.info("Sentry status: enabled={} (SDK.isEnabled={}), environment='{}', release='{}', dsnConfigured={}",
                enabled, enabled, sentryEnvironment == null ? "" : sentryEnvironment,
                sentryRelease == null ? "" : sentryRelease, dsnConfigured);
        if (enabled && !dsnConfigured) {
            log.warn("Sentry is enabled but DSN is not configured; events will not be sent.");
        }
    }
}
