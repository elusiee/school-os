package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.security.ratelimit.ClientIpResolver;
import com.empuci.school_mgt_system.security.ratelimit.IpLocationResolver;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitProperties;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitingAssessmentKioskHeartbeatTest {

    @Test
    void keysFrequentHeartbeatByHashedDeviceCredentialInsteadOfSharedVenueIp() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        RateLimitBucketStore bucketStore = mock(RateLimitBucketStore.class);
        ClientIpResolver ipResolver = mock(ClientIpResolver.class);
        IpLocationResolver locationResolver = mock(IpLocationResolver.class);
        RateLimitingInterceptor interceptor = new RateLimitingInterceptor(
                properties, bucketStore, ipResolver, locationResolver);
        when(ipResolver.resolve(org.mockito.ArgumentMatchers.any())).thenReturn("192.0.2.8");
        when(bucketStore.consume(anyList())).thenReturn(new RateLimitBucketStore.Decision(true, 0));

        String deviceToken = "A".repeat(43);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/school/api/v1/public/assessment-device-client/heartbeat");
        request.setCookies(new Cookie("schoolos_exam_device", deviceToken));

        boolean accepted = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(accepted).isTrue();
        var buckets = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(bucketStore).consume(buckets.capture());
        @SuppressWarnings("unchecked")
        List<RateLimitBucketStore.Bucket> captured = buckets.getValue();
        assertThat(captured).extracting(RateLimitBucketStore.Bucket::key)
                .containsExactly("device:" + digest(deviceToken));
        assertThat(captured.getFirst().key()).doesNotContain(deviceToken);
    }

    private String digest(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
