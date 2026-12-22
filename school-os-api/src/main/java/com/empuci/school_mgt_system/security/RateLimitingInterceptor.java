package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.security.ratelimit.ClientIpResolver;
import com.empuci.school_mgt_system.security.ratelimit.IpLocationResolver;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitProperties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Cookie;

import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class RateLimitingInterceptor implements HandlerInterceptor {

    private static final Pattern DEVICE_ID_PATTERN =
            Pattern.compile("[A-Za-z0-9._-]{16,128}");
    private static final String ASSESSMENT_DEVICE_COOKIE = "schoolos_exam_device";

    private final RateLimitProperties properties;
    private final RateLimitBucketStore bucketStore;
    private final ClientIpResolver clientIpResolver;
    private final IpLocationResolver locationResolver;

    public RateLimitingInterceptor(
            RateLimitProperties properties,
            RateLimitBucketStore bucketStore,
            ClientIpResolver clientIpResolver,
            IpLocationResolver locationResolver) {

        this.properties = properties;
        this.bucketStore = bucketStore;
        this.clientIpResolver = clientIpResolver;
        this.locationResolver = locationResolver;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) throws IOException {

        if (!properties.isEnabled()) {
            return true;
        }

        String clientIp = clientIpResolver.resolve(request);

        List<RateLimitBucketStore.Bucket> buckets =
                new ArrayList<>();

        String assessmentDeviceToken = assessmentDeviceToken(request);
        boolean trustedDeviceHeartbeat = isAssessmentDeviceHeartbeat(request)
                && assessmentDeviceToken != null
                && properties.getDevice().isEnabled();

        // Enrolled kiosks heartbeat on one shared venue IP, so key that route by its
        // HttpOnly device credential rather than applying the aggregate IP bucket.
        if (!trustedDeviceHeartbeat) {
            addBucket(
                    buckets,
                    "ip:" + clientIp,
                    properties.getIp()
            );
        }

        // Device-based limit: use the authenticated kiosk cookie for heartbeats,
        // otherwise accept the configured device header.
        if (properties.getDevice().isEnabled()) {
            String deviceId = trustedDeviceHeartbeat
                    ? digest(assessmentDeviceToken)
                    : deviceHeader(request);

            if (deviceId != null
                    && DEVICE_ID_PATTERN.matcher(deviceId).matches()) {

                addBucket(
                        buckets,
                        "device:" + deviceId,
                        properties.getDevice()
                );
            }
        }

        // 3. Account-based limit: authenticated accounts only.
        String accountId = resolveAccountId();

        if (accountId != null
                && properties.getAccount().isEnabled()) {

            addBucket(
                    buckets,
                    "account:" + accountId,
                    properties.getAccount()
            );
        }

        // 4. Optional location-based limit.
        if (properties.getLocation().isEnabled()) {

            String locationKey =
                    locationResolver.resolveLocationKey(clientIp);

            if (locationKey != null && !locationKey.isBlank()) {

                addBucket(
                        buckets,
                        "location:" + locationKey,
                        properties.getLocation()
                );
            }
        }

        final RateLimitBucketStore.Decision decision;

        try {
            decision = bucketStore.consume(buckets);

        } catch (RuntimeException exception) {

            /*
             * Redis outage policy:
             * fail closed by default, returning 503.
             * Only bypass the limiter if Redis is configured and
             * the operator has explicitly enabled fail-open.
             */
            boolean redisSelected =
                    "redis".equalsIgnoreCase(properties.getStorage());

            if (redisSelected
                    && properties.getRedis().isFailOpen()) {
                return true;
            }

            response.setStatus(
                    HttpServletResponse.SC_SERVICE_UNAVAILABLE
            );

            response.setContentType(
                    MediaType.APPLICATION_JSON_VALUE
            );

            response.setCharacterEncoding(
                    StandardCharsets.UTF_8.name()
            );

            response.getWriter().write("""
                    {
                      "status": 503,
                      "error": "Rate limiting temporarily unavailable"
                    }
                    """);

            return false;
        }

        if (decision.allowed()) {
            return true;
        }

        // Rate limit exceeded.
        response.setStatus(
                org.springframework.http.HttpStatus.TOO_MANY_REQUESTS.value()
        );

        response.setHeader(
                "Retry-After",
                Long.toString(
                        Math.max(1, decision.retryAfterSeconds())
                )
        );

        response.setContentType(
                MediaType.APPLICATION_JSON_VALUE
        );

        response.setCharacterEncoding(
                StandardCharsets.UTF_8.name()
        );

        response.getWriter().write("""
                {
                  "status": 429,
                  "error": "Too many requests",
                  "message": "Rate limit exceeded. Please retry later."
                }
                """);

        return false;
    }

    private void addBucket(
            List<RateLimitBucketStore.Bucket> buckets,
            String key,
            RateLimitProperties.Dimension dimension) {

        if (!dimension.isEnabled() || dimension.getLimit() <= 0) {
            return;
        }

        long seconds = dimension.getWindowSeconds();

        if (seconds <= 0) {
            throw new IllegalStateException(
                    "Rate limit window must be greater than zero"
            );
        }

        buckets.add(
                new RateLimitBucketStore.Bucket(
                        key,
                        dimension.getLimit(),
                        Duration.ofSeconds(seconds)
                )
        );
    }

    /**
     * Returns a stable account identifier from the authenticated
     * server-side SecurityContext. Never reads an account ID from
     * a request header or request parameter.
     */
    private String resolveAccountId() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }

        if (authentication instanceof JwtAuthenticationToken jwtAuth) {

            String subject = jwtAuth.getToken().getSubject();

            if (subject != null && !subject.isBlank()) {
                return subject;
            }
        }

        String name = authentication.getName();

        if (name == null
                || name.isBlank()
                || "anonymousUser".equalsIgnoreCase(name)) {
            return null;
        }

        return name;
    }

    private boolean isAssessmentDeviceHeartbeat(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod())
                && request.getRequestURI() != null
                && request.getRequestURI().contains("/public/assessment-device-client/heartbeat");
    }

    private String assessmentDeviceToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie cookie : cookies) {
            if (ASSESSMENT_DEVICE_COOKIE.equals(cookie.getName())
                    && cookie.getValue() != null
                    && DEVICE_ID_PATTERN.matcher(cookie.getValue()).matches()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private String deviceHeader(HttpServletRequest request) {
        String deviceHeader = properties.getDevice().getHeader();
        if (deviceHeader == null || deviceHeader.isBlank()) {
            deviceHeader = "X-Device-Id";
        }
        String deviceId = request.getHeader(deviceHeader);
        return deviceId != null && DEVICE_ID_PATTERN.matcher(deviceId).matches() ? deviceId : null;
    }

    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}