package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class TenantInterceptor implements HandlerInterceptor {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(TenantInterceptor.class);
    private final OrganizationRepository organizationRepository;

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler) throws Exception {
        String path = request.getRequestURI();
        boolean deviceClientRequest = path.contains("/public/assessment-device-client/");
        boolean assessmentAttemptRequest = path.contains("/public/assessment-attempts/");

        // 1. PRODUCTION EXEMPTION FILTER: Whitelist public system endpoints
        // Note: Adjusted with wildcards (**) because public assets are now nested under the path variables prefix
        if (path.contains("/api/v1/auth/login") ||
                path.contains("/api/v1/auth/verify-email") ||
                path.contains("/api/v1/auth/resend-verification") ||
                path.equals("/api/v1/auth/register") ||
                path.contains("/api/v1/auth/logout") ||
                path.contains("/api/v1/test/test-logs") ||
                path.contains("/api/v1/auth/refresh-token") ||
                path.contains("/api/v1/finance/webhooks/") ||
                path.contains("/public/timetable") ||
                path.contains("/public/assessments") ||
                path.contains("/public/forms") ||
                path.contains("/api/v1/public/schools/resolve") ||
                path.contains("/v3/api-docs") ||
                path.contains("/swagger-ui") ||
                path.equals("/swagger-ui.html") ||
                path.equals("/error")) {
            return true;
        }

        // 2. PATH-BASED TENANT RESOLUTION: Extract the school slug from Spring MVC route metadata
        @SuppressWarnings("unchecked")
        Map<String, String> pathVariables = (Map<String, String>) request
                .getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);

        if (pathVariables == null || !pathVariables.containsKey("schoolSlug")) {
            log.warn("Tenant Isolation Blocked: Request path [{}] rejected due to missing workspace identifier in route path.", path);
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\": \"Tenant Context Missing\", \"message\": \"Missing multi-tenant workspace context path slug variable.\"}");
            return false;
        }

        String schoolSlug = pathVariables.get("schoolSlug");
        UUID organizationId;

        try {
            // Retrieve organization from DB by slug to verify ownership boundaries
            Organization organization = organizationRepository.findBySlug(schoolSlug)
                    .orElseThrow(() -> new ResourceNotFoundException("School workspace '" + schoolSlug + "' does not exist."));
            organizationId = organization.getId();
        } catch (ResourceNotFoundException e) {
            log.warn("Tenant Isolation Blocked: School workspace slug [{}] does not exist in registry database.", schoolSlug);
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\": \"Workspace Not Found\", \"message\": \"" + e.getMessage() + "\"}");
            return false;
        }

        // 3. AUTHENTICATION & SECURITY CROSS-CHECK: Verify JWT authenticity state context
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if ((authentication == null || !authentication.isAuthenticated())
                && !deviceClientRequest && !assessmentAttemptRequest) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return false;
        }

        // 4. CROSS-TENANT ATTACK PREVENTION: Confirm user's token claims match the URL path tenant
        Object details = authentication == null ? null : authentication.getDetails();
        if (details instanceof Map<?, ?> claims) {
            Object tokenOrgIdObj = claims.get("organization_id");

            if (tokenOrgIdObj != null) {
                UUID tokenOrganizationId = UUID.fromString(tokenOrgIdObj.toString().trim());

                // Cross-check: Ensure the organization ID inside their token matches the school slug in the URL
                if (!tokenOrganizationId.equals(organizationId)) {
                    log.error("Tenant Boundary Violation Prevented! User token tenant [{}] attempted to access resource path of tenant [{}].", tokenOrganizationId, organizationId);
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\": \"Security Boundary Violation\", \"message\": \"Access denied. Your security clearance token does not match this workspace domain path.\"}");
                    return false;
                }
            } else {
                log.warn("Tenant Context Mismatch: User credentials token contains no organizational verification fields.");
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return false;
            }
        }

        // 5. CONTEXT INITIALIZATION: Bind context variables safely to current thread runtime execution
        TenantContext.setOrganizationId(organizationId);

        // 6. MDC LOGGER INJECTION: Connect tracking metadata to logging system
        MDC.put("tenant_id", organizationId.toString());

        return true;
    }

    @Override
    public void afterCompletion(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler, Exception ex) {
        // Prevent ThreadLocal memory leaks across thread pools
        TenantContext.clear();

        // Flush MDC logger context state from worker thread
        MDC.remove("tenant_id");
    }
}
