package com.empuci.school_mgt_system.config;

import io.sentry.SentryOptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "sentry.enabled=true",
        "sentry.dsn=https://public@example.ingest.sentry.io/1"
})
class SentryPrivacyConfigTest {

    @Autowired(required = false)
    private SentryOptions sentryOptions;

    @Test
    void privacyDefaultsApplied() {
        // If options bean not directly exposed, this test is informational; main checks are via config class logic.
        assertNotNull(sentryOptions, "SentryOptions should be available when Sentry is configured");
        assertFalse(sentryOptions.isSendDefaultPii());
        assertEquals(SentryOptions.RequestSize.NONE, sentryOptions.getMaxRequestBodySize());
        assertNotNull(sentryOptions.getDataCollection());
        assertEquals(Boolean.FALSE, sentryOptions.getDataCollection().getUserInfo());
        assertNotNull(sentryOptions.getBeforeSend());
        assertNotNull(sentryOptions.getBeforeBreadcrumb());
    }
}
