package com.empuci.school_mgt_system.common.portal;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class PortalUrlBuilderTest {

    private PortalUrlBuilder builder() {
        PortalUrlBuilder builder = new PortalUrlBuilder();
        ReflectionTestUtils.setField(builder, "portalBaseUrl", "http://localhost:5173");
        ReflectionTestUtils.setField(builder, "adminPortalBaseUrl", "http://localhost:5174");
        ReflectionTestUtils.setField(builder, "apiBaseUrl", "https://api.test/");
        ReflectionTestUtils.setField(builder, "apiVersion", "v1");
        return builder;
    }

    @Test
    void verifyEmailUrlTargetsThePublicBackendCallback() {
        String url = builder().getVerifyEmailUrl("sunrise", "raw-token");

        assertThat(url).isEqualTo("https://api.test/sunrise/api/v1/auth/verify-email?token=raw-token");
    }

    @Test
    void verifyEmailUrlEncodesTheToken() {
        String url = builder().getVerifyEmailUrl("sunrise", "a b+c/d");

        assertThat(url).endsWith("?token=a+b%2Bc%2Fd");
    }
}
