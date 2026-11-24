package com.empuci.school_mgt_system.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrontendOriginFilterTest {

    private static final String[] PORTALS = {
            "http://localhost:5173", "http://localhost:5174"
    };
    private static final String[] WEBHOOK_EXEMPTIONS = {
            "/api/v1/finance/webhooks/**", "/**/api/v1/finance/webhooks/**"
    };

    private static FrontendOriginFilter filter(
            boolean enabled,
            boolean scanEnabled,
            String scanHeader,
            String scanToken
    ) {
        return new FrontendOriginFilter(
                enabled, PORTALS, WEBHOOK_EXEMPTIONS, scanEnabled, scanHeader, scanToken
        );
    }

    private static MockHttpServletRequest request(String method, String uri) {
        return new MockHttpServletRequest(method, uri);
    }

    private static int run(FrontendOriginFilter filter, MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicInteger calls = new AtomicInteger();
        FilterChain chain = (req, res) -> calls.incrementAndGet();
        filter.doFilter(request, response, chain);
        return response.getStatus();
    }

    @Test
    void allowsConfiguredPortalOrigin() throws Exception {
        MockHttpServletRequest request = request("GET", "/greenfield-academy/api/v1/students");
        request.addHeader("Origin", "http://localhost:5173");

        assertEquals(200, run(filter(true, false, "X-ZAP-Scan-Token", ""), request));
    }

    @Test
    void allowsAdminPortalOriginOnAdminApi() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/v1/admin/admins");
        request.addHeader("Origin", "http://localhost:5174");

        assertEquals(200, run(filter(true, false, "X-ZAP-Scan-Token", ""), request));
    }

    @Test
    void rejectsMissingDisallowedAndWildcardOrigins() throws Exception {
        FrontendOriginFilter filter = filter(true, false, "X-ZAP-Scan-Token", "");

        assertEquals(403, run(filter, request("GET", "/greenfield-academy/api/v1/students")));

        MockHttpServletRequest evil = request("GET", "/greenfield-academy/api/v1/students");
        evil.addHeader("Origin", "https://evil.example");
        assertEquals(403, run(filter, evil));

        MockHttpServletRequest wildcard = request("GET", "/greenfield-academy/api/v1/students");
        wildcard.addHeader("Origin", "*");
        assertEquals(403, run(filter, wildcard));
    }

    @Test
    void preflightStillRequiresAnAllowedOrigin() throws Exception {
        FrontendOriginFilter filter = filter(true, false, "X-ZAP-Scan-Token", "");

        MockHttpServletRequest rejected = request("OPTIONS", "/api/v1/admin/admins");
        rejected.addHeader("Origin", "http://localhost:9999");
        assertEquals(403, run(filter, rejected));

        MockHttpServletRequest allowed = request("OPTIONS", "/api/v1/admin/admins");
        allowed.addHeader("Origin", "http://localhost:5174");
        assertEquals(200, run(filter, allowed));
    }

    @Test
    void exemptWebhookPathsDoNotNeedAnOrigin() throws Exception {
        FrontendOriginFilter filter = filter(true, false, "X-ZAP-Scan-Token", "");

        assertEquals(200, run(filter, request("POST", "/api/v1/finance/webhooks/paystack")));
        assertEquals(
                200,
                run(filter, request("POST", "/greenfield-academy/api/v1/finance/webhooks/paystack"))
        );
    }

    @Test
    void nonApiPathsAreUnaffected() throws Exception {
        MockHttpServletRequest request = request("GET", "/actuator/health");

        assertEquals(200, run(filter(true, false, "X-ZAP-Scan-Token", ""), request));
    }

    @Test
    void scanTokenBypassesOriginOnlyWhenExplicitlyEnabled() throws Exception {
        MockHttpServletRequest request = request("GET", "/greenfield-academy/api/v1/students");
        request.addHeader("X-ZAP-Scan-Token", "scan-secret");

        assertEquals(403, run(filter(true, false, "X-ZAP-Scan-Token", "scan-secret"), request));
        assertEquals(200, run(filter(true, true, "X-ZAP-Scan-Token", "scan-secret"), request));

        MockHttpServletRequest wrong = request("GET", "/greenfield-academy/api/v1/students");
        wrong.addHeader("X-ZAP-Scan-Token", "wrong");
        assertEquals(403, run(filter(true, true, "X-ZAP-Scan-Token", "scan-secret"), wrong));
    }

    @Test
    void blankConfiguredScanTokenFailsClosed() throws Exception {
        MockHttpServletRequest request = request("GET", "/greenfield-academy/api/v1/students");
        request.addHeader("X-ZAP-Scan-Token", "");

        assertEquals(403, run(filter(true, true, "X-ZAP-Scan-Token", ""), request));
        assertEquals(403, run(filter(true, true, "X-ZAP-Scan-Token", "   "), request));
    }

    @Test
    void disabledFilterDoesNotRequireAnOrigin() throws Exception {
        assertEquals(200, run(filter(false, false, "X-ZAP-Scan-Token", ""),
                request("GET", "/greenfield-academy/api/v1/students")));
    }

    @Test
    void rejectionSetsVaryAndJsonBody() throws Exception {
        MockHttpServletRequest request = request("GET", "/greenfield-academy/api/v1/students");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicInteger calls = new AtomicInteger();
        FilterChain chain = (req, res) -> calls.incrementAndGet();

        filter(true, false, "X-ZAP-Scan-Token", "").doFilter(request, response, chain);

        assertEquals(0, calls.get());
        assertEquals(403, response.getStatus());
        assertEquals("Origin", response.getHeader("Vary"));
        assertTrue(response.getContentAsString().contains("not allowed"));
    }
}
