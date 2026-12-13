package com.empuci.school_mgt_system.security.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpResolverTest {

    private ClientIpResolver resolver(boolean proxyEnabled, List<String> trustedProxies) {
        RateLimitProperties properties = new RateLimitProperties();
        properties.getProxy().setEnabled(proxyEnabled);
        properties.getProxy().setTrustedProxies(trustedProxies);
        return new ClientIpResolver(properties);
    }

    @Test
    void directClientRequestUsesRemoteAddress() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.7");

        assertEquals("198.51.100.7", resolver(false, List.of()).resolve(request));
    }

    @Test
    void spoofedForwardedHeaderIsIgnoredWhenPeerIsNotATrustedProxy() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.7");
        request.addHeader("X-Forwarded-For", "10.0.0.1");

        assertEquals("198.51.100.7", resolver(true, List.of("10.0.0.0/8")).resolve(request));
    }

    @Test
    void trustedProxyChainUsesRightMostUntrustedAddress() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("X-Forwarded-For", "203.0.113.9, 192.0.2.4");

        assertEquals("192.0.2.4", resolver(true, List.of("10.0.0.0/8", "203.0.113.9")).resolve(request));
    }

    @Test
    void multipleForwardedAddressesAreWalkedFromTheTrustedProxySide() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("X-Forwarded-For", "203.0.113.1, 198.51.100.2, 192.0.2.3");

        assertEquals("192.0.2.3", resolver(true, List.of("10.0.0.0/8")).resolve(request));
    }

    @Test
    void malformedForwardedHeaderFallsBackToRemoteAddress() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("X-Forwarded-For", "not-an-ip, 192.0.2.3");

        assertEquals("10.0.0.5", resolver(true, List.of("10.0.0.0/8")).resolve(request));
    }
}
