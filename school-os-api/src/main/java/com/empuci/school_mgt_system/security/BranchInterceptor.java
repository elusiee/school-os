package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class BranchInterceptor implements HandlerInterceptor {

    private static final String BRANCH_HEADER = "X-Active-Branch";

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(BranchInterceptor.class);

    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;
    private final BranchRepository branchRepository;

    @Override
    public boolean preHandle(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler
    ) throws Exception {

        String path = request.getRequestURI();

        /*
         * ============================================================
         * 1. EXEMPT ROUTES
         * ============================================================
         *
         * These routes do not require an active branch context.
         */
        if (isExemptPath(path)) {
            return true;
        }

        /*
         * ============================================================
         * 2. REQUIRE AUTHENTICATION
         * ============================================================
         */
        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated()) {

            response.setStatus(
                    HttpServletResponse.SC_UNAUTHORIZED
            );

            return false;
        }

        /*
         * ============================================================
         * 3. GET CURRENT AUTHENTICATED USER
         * ============================================================
         */
        UUID userId =
                securityContextHelper.getAuthenticatedUserId();

        UUID organizationId =
                securityContextHelper.getAuthenticatedOrganizationId();

        if (userId == null || organizationId == null) {

            log.warn(
                    "Branch Interceptor: Missing authenticated user " +
                            "or organization context."
            );

            response.setStatus(
                    HttpServletResponse.SC_UNAUTHORIZED
            );

            return false;
        }

        /*
         * ============================================================
         * 4. READ ACTIVE BRANCH
         * ============================================================
         */
        String branchHeader =
                request.getHeader(BRANCH_HEADER);

        /*
         * ============================================================
         * 5. NO ACTIVE BRANCH
         * ============================================================
         *
         * No header can mean:
         *
         * - organization-level operation
         * - intentionally unscoped/global operation
         *
         * We ask AuthorizationService whether the user has an
         * organization-level assignment.
         */
        if (branchHeader == null ||
                branchHeader.isBlank()) {

            boolean hasOrganizationScope =
                    authorizationService.hasOrganizationScope(
                            userId,
                            organizationId
                    );

            if (hasOrganizationScope) {

                BranchContext.setBranchId(null);

                log.debug(
                        "Branch Interceptor: User {} has " +
                                "organization-level authorization. " +
                                "No branch context required.",
                        userId
                );

                return true;
            }

            /*
             * User has only branch-scoped assignments, therefore
             * they MUST tell us which branch they are operating in.
             */
            return missingBranchContext(response);
        }

        /*
         * ============================================================
         * 6. PARSE BRANCH UUID
         * ============================================================
         */
        UUID activeBranchId;

        try {

            activeBranchId =
                    UUID.fromString(branchHeader.trim());

        } catch (IllegalArgumentException ex) {

            return invalidBranchContext(response);
        }

        /*
         * ============================================================
         * 7. AUTHORIZE USER AGAINST THE BRANCH
         * ============================================================
         *
         * This is the important security check.
         *
         * We DO NOT trust the X-Active-Branch header by itself.
         *
         * AuthorizationService checks:
         *
         *   organization assignment
         *              OR
         *   branch assignment for this exact branch
         */
        if (!branchRepository.existsByIdAndOrganizationId(activeBranchId, organizationId)) {
            return invalidBranchContext(response);
        }
        boolean hasBranchAccess =
                authorizationService.hasBranchAccess(
                        userId,
                        organizationId,
                        activeBranchId
                );

        if (!hasBranchAccess) {

            log.warn(
                    "Branch Interceptor: User {} attempted " +
                            "to access unauthorized branch {}.",
                    userId,
                    activeBranchId
            );

            response.setStatus(
                    HttpServletResponse.SC_FORBIDDEN
            );

            response.setContentType("application/json");

            response.getWriter().write(
                    """
                    {
                        "error": "Access Denied",
                        "message": "You do not have access to this branch."
                    }
                    """
            );

            return false;
        }

        /*
         * ============================================================
         * 8. VALID BRANCH CONTEXT
         * ============================================================
         */
        BranchContext.setBranchId(activeBranchId);

        MDC.put(
                "branch_id",
                activeBranchId.toString()
        );

        log.debug(
                "Branch Interceptor: User {} authorized for branch {}.",
                userId,
                activeBranchId
        );

        return true;
    }

    @Override
    public void afterCompletion(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler,
            Exception ex
    ) {

        /*
         * ThreadLocal cleanup.
         */
        BranchContext.clear();

        MDC.remove("branch_id");
    }

    private boolean isExemptPath(String path) {

        return path.contains("/api/v1/auth/")
                || path.contains("/parents/me/children")
                || path.contains("/parents/me/assignments")
                || path.contains("/parents/me/hostel")
                || path.contains("/parents/me/transport")
                || path.contains("/api/v1/children/")
                || path.contains("/public/timetable")
                || path.contains("/public/assessments")
                || path.contains("/public/assessment-device-client/")
                || path.contains("/public/assessment-attempts/")
                || path.contains("/public/forms")
                || path.contains("/finance/webhooks/")
                || path.contains("/calendar-events")
                || path.contains("/test/test-logs")
                || path.contains("/v3/api-docs")
                || path.contains("/swagger-ui")
                || path.equals("/swagger-ui.html")
                || path.equals("/error");
    }

    private boolean missingBranchContext(
            HttpServletResponse response
    ) throws Exception {

        response.setStatus(
                HttpServletResponse.SC_BAD_REQUEST
        );

        response.setContentType("application/json");

        response.getWriter().write(
                """
                {
                    "error": "Missing branch context",
                    "message": "The X-Active-Branch header is required for this operation."
                }
                """
        );

        return false;
    }

    private boolean invalidBranchContext(
            HttpServletResponse response
    ) throws Exception {

        response.setStatus(
                HttpServletResponse.SC_BAD_REQUEST
        );

        response.setContentType("application/json");

        response.getWriter().write(
                """
                {
                    "error": "Invalid branch context",
                    "message": "The X-Active-Branch header must contain a valid UUID."
                }
                """
        );

        return false;
    }
}