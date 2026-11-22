package com.empuci.school_mgt_system.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Browser-origin gate for the JSON API.
 *
 * <p>CORS tells browsers which responses may be read; it is not an access control check.
 * This filter rejects API requests whose {@code Origin} header is not one of the explicitly
 * configured frontends, so a page opened from an unrelated origin cannot drive the API even
 * when it uses a valid token. Non-browser clients are intentionally blocked too; server-to-
 * server paths such as payment webhooks are listed in {@code exempt-paths}.</p>
 *
 * <p>The optional scan exemption is off by default. It is a token-held, time-bounded
 * operational switch: enable the backend flag only while an isolated ZAP scan is running,
 * then turn it off again. A blank configured token always fails closed.</p>
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class FrontendOriginFilter extends OncePerRequestFilter {

    public static final String DEFAULT_SCAN_HEADER = "X-ZAP-Scan-Token";

    /** /api/v1/**, /{schoolSlug}/api/v1/** and the SpringDoc browser endpoints. */
    private static final Pattern PROTECTED_PATH = Pattern.compile(
            "^(?:/[^/]+)?/api/[^/]+(?:/.*)?$|^(?:/v3/api-docs(?:/.*)?|/swagger-ui(?:/.*)?|/swagger-ui\\.html)$",
            Pattern.CASE_INSENSITIVE
    );

    private final boolean enabled;
    private final Set<String> allowedOrigins;
    private final List<String> exemptPathPatterns;
    private final boolean scanExemptionEnabled;
    private final String scanHeaderName;
    private final String scanToken;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public FrontendOriginFilter(
            @Value("${app.api.origin-filter.enabled:true}") boolean enabled,
            @Value("${app.api.origin-filter.allowed-origins:${app.cors.allowed-origins:http://localhost:5173,http://localhost:5174}}")
            String[] allowedOrigins,
            @Value("${app.api.origin-filter.exempt-paths:}") String[] exemptPaths,
            @Value("${app.api.origin-filter.scan-exemption.enabled:false}") boolean scanExemptionEnabled,
            @Value("${app.api.origin-filter.scan-exemption.header:X-ZAP-Scan-Token}") String scanHeaderName,
            @Value("${app.api.origin-filter.scan-exemption.token:}") String scanToken
    ) {
        this.enabled = enabled;
        this.allowedOrigins = Arrays.stream(allowedOrigins)
                .map(FrontendOriginFilter::normaliseOrigin)
                .filter(value -> !value.isEmpty())
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        this.exemptPathPatterns = Arrays.stream(exemptPaths)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
        this.scanExemptionEnabled = scanExemptionEnabled;
        this.scanHeaderName = scanHeaderName == null || scanHeaderName.isBlank()
                ? DEFAULT_SCAN_HEADER : scanHeaderName.trim();
        this.scanToken = scanToken == null ? "" : scanToken.trim();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        String path = request.getRequestURI();
        return path == null || !isProtectedPath(path, request.getContextPath())
                || isExemptPath(path, request.getContextPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isScanExempt(request)) {
            chain.doFilter(request, response);
            return;
        }

        String suppliedOrigin = normaliseOrigin(request.getHeader(HttpHeaders.ORIGIN));
        response.addHeader(HttpHeaders.VARY, HttpHeaders.ORIGIN);
        if (suppliedOrigin.isEmpty() || !allowedOrigins.contains(suppliedOrigin)) {
            log.warn("Blocked API request with missing or disallowed Origin: method={} path={} origin={}",
                    request.getMethod(), request.getRequestURI(),
                    suppliedOrigin.isEmpty() ? "<missing>" : suppliedOrigin);
            reject(response);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isProtectedPath(String path, String contextPath) {
        return PROTECTED_PATH.matcher(withoutContextPath(path, contextPath)).matches();
    }

    private boolean isExemptPath(String path, String contextPath) {
        if (exemptPathPatterns.isEmpty()) {
            return false;
        }
        String relative = withoutContextPath(path, contextPath);
        return exemptPathPatterns.stream().anyMatch(pattern -> pathMatcher.match(pattern, relative));
    }

    private static String withoutContextPath(String path, String contextPath) {
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            return path.substring(contextPath.length());
        }
        return path;
    }

    private boolean isScanExempt(HttpServletRequest request) {
        if (!scanExemptionEnabled || scanToken.isEmpty()) {
            return false;
        }
        String presented = request.getHeader(scanHeaderName);
        if (presented == null || presented.isBlank()) {
            return false;
        }
        byte[] expected = scanToken.getBytes(StandardCharsets.UTF_8);
        byte[] actual = presented.trim().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    private static String normaliseOrigin(String value) {
        if (value == null || value.isBlank() || "*".equals(value.trim())) {
            return "";
        }
        try {
            URI uri = URI.create(value.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || uri.getUserInfo() != null) {
                return "";
            }
            String rawPath = uri.getRawPath();
            if (rawPath != null && !rawPath.isEmpty() && !"/".equals(rawPath)) {
                return "";
            }
            if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
                return "";
            }
            String authority = host.toLowerCase(Locale.ROOT);
            if (uri.getPort() >= 0) {
                authority += ":" + uri.getPort();
            }
            return scheme.toLowerCase(Locale.ROOT) + "://" + authority;
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    private static void reject(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"timestamp\":\"" + Instant.now() + "\",\"status\":403,"
                + "\"error\":\"Forbidden\",\"message\":\"This Origin is not allowed to call the API.\"}");
    }
}
