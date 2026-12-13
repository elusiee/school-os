package com.empuci.school_mgt_system.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Resolves the explicit recruitment scope from {@code X-Recruitment-Scope}.
 *
 * <p>Registered only for school-side recruitment endpoints. The default is always
 * {@code CURRENT_BRANCH}; an absent header is never treated as school-wide access.
 * This is a request-shape guard only — services remain authoritative for permission
 * and branch checks.</p>
 */
public class RecruitmentScopeInterceptor implements HandlerInterceptor {

    public static final String HEADER_NAME = "X-Recruitment-Scope";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String value = request.getHeader(HEADER_NAME);
        if (value == null || value.isBlank()) {
            RecruitmentScopeContext.set(RecruitmentScopeContext.CURRENT_BRANCH);
            return true;
        }

        String scope = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!RecruitmentScopeContext.CURRENT_BRANCH.equals(scope)
                && !RecruitmentScopeContext.ALL_CAMPUSES.equals(scope)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported recruitment scope: " + value);
        }
        if (RecruitmentScopeContext.ALL_CAMPUSES.equals(scope)
                && BranchContext.getBranchId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "All Campuses scope cannot be combined with an active branch");
        }

        RecruitmentScopeContext.set(scope);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        RecruitmentScopeContext.clear();
    }
}
