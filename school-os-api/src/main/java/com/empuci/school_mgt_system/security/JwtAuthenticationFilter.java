package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.service.AuthorizationService;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.*;

@Component
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final AuthorizationService authorizationService;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            AuthorizationService authorizationService
    ) {
        this.jwtService = jwtService;
        this.authorizationService = authorizationService;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        log.info("[TENANT-JWT] ENTER {} {}", request.getMethod(), request.getRequestURI());

        String path = request.getRequestURI();

        if (path.contains("/auth/login")
                || path.contains("/auth/resend-verification")
                || path.contains("/auth/refresh-token")
                || path.contains("/finance/webhooks/")
                || path.contains("/public/timetable")
                || path.contains("/public/assessments")
                || path.contains("/public/assessment-device-client/")
                || path.contains("/public/assessment-attempts/")
                || path.contains("/public/forms")
                || path.contains("/v3/api-docs")
                || path.contains("/swagger-ui")
                || path.equals("/swagger-ui.html")
                || path.equals("/error")) {

            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");

        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7);

        try {

            Claims claims = jwtService.parseClaims(token);

            // Defensive isolation: discovery/selection/candidate tokens are never school sessions,
            // even if a deployment accidentally shares a signing secret.
            String tokenType = claims.get("typ", String.class);
            if ("school-discovery".equals(tokenType)
                    || "school-selection".equals(tokenType)
                    || "career-candidate".equals(tokenType)) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            UUID userId =
                    UUID.fromString(claims.getSubject());

            UUID organizationId =
                    UUID.fromString(
                            claims.get("organization_id", String.class)
                    );

            String email =
                    claims.get("email", String.class);

            /*
             * Load CURRENT authorization from database/cache.
             */
            UUID branchId = null;
            String branchHeader = request.getHeader("X-Active-Branch");
            String requestPath = request.getRequestURI();
            boolean branchContextExempt = requestPath.contains("/api/v1/auth/")
                    || requestPath.contains("/parents/me/children")
                    || requestPath.contains("/parents/me/assignments")
                    || requestPath.contains("/parents/me/hostel")
                    || requestPath.contains("/parents/me/transport")
                    || requestPath.contains("/finance/webhooks/")
                    || requestPath.contains("/calendar-events")
                    || requestPath.contains("/test/test-logs")
                    || requestPath.contains("/v3/api-docs")
                    || requestPath.contains("/swagger-ui")
                    || requestPath.contains("/organizations/me")
                    || requestPath.endsWith("/api/v1/branches");
            if (!branchContextExempt && branchHeader != null && !branchHeader.isBlank()) {
                try {
                    branchId = UUID.fromString(branchHeader.trim());
                } catch (IllegalArgumentException ignored) {
                    // BranchInterceptor reports malformed branch context.
                }
            }

            Set<String> permissions = authorizationService.getUserPermissions(
                    userId, organizationId, branchId);

            List<GrantedAuthority> authorities =
                    new ArrayList<>();

            /*
             * Permission authorities
             */
            permissions.forEach(permission ->
                    authorities.add(
                            new SimpleGrantedAuthority(permission)
                    )
            );

            AuthenticatedUser principal =
                    new AuthenticatedUser(
                            userId,
                            organizationId,
                            email
                    );

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            authorities
                    );

            authentication.setDetails(claims);

            SecurityContextHolder
                    .getContext()
                    .setAuthentication(authentication);

            TenantContext.setUserId(userId);
            TenantContext.setOrganizationId(organizationId);

        } catch (Exception ex) {

            SecurityContextHolder.clearContext();
            log.debug("JWT authentication rejected for path {} ({})", path, ex.getClass().getSimpleName());
            log.warn("Tenant JWT rejected for {}: {} - {}",
                    request.getRequestURI(), ex.getClass().getSimpleName(), ex.getMessage(), ex);

        }

        try {
//            log.info("[TENANT-JWT] EXIT {} {} auth={}",
//                    request.getMethod(), request.getRequestURI(),
//                    SecurityContextHolder.getContext().getAuthentication());
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
