package com.empuci.school_mgt_system.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.empuci.school_mgt_system.security.AuthenticatedUser;

@Component
public class IdempotencyInterceptor implements HandlerInterceptor {

    private final Cache idempotencyCache;

    public IdempotencyInterceptor(CacheManager cacheManager) {
        this.idempotencyCache = cacheManager.getCache("idempotency");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // Enforce idempotency on state-changing requests (POST, PUT, PATCH)
        String method = request.getMethod();
        if (!"POST".equals(method) && !"PUT".equals(method) && !"PATCH".equals(method)) {
            return true;
        }

        String key = request.getHeader("X-Idempotency-Key");
        if (key == null || key.isBlank()) {
            return true; // Fallback: allow request if frontend didn't supply key
        }
        if (key.length() > 128 || !key.matches("[A-Za-z0-9._:-]+")) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Bad Request\",\"message\":\"X-Idempotency-Key must be 1-128 safe characters.\"}");
            return false;
        }

        // Composite lock key bound to user context identity execution line
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String actorKey = authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user
                ? user.organizationId() + ":" + user.userId() : "anonymous";
        String lockKey = actorKey + ":" + method + ":" + request.getRequestURI() + ":" + key;

        synchronized (idempotencyCache) {
            Cache.ValueWrapper existing = idempotencyCache.get(lockKey);
            if (existing != null) {
                response.setStatus(HttpServletResponse.SC_CONFLICT);
                response.setContentType("application/json");
                response.getWriter().write("{\"error\": \"Conflict\", \"message\": \"Duplicate request detected. Action is already being processed.\"}");
                return false;
            }
            // Hold lock in RAM (Value 'PROCESSING')
            idempotencyCache.put(lockKey, "PROCESSING");
        }

        request.setAttribute("activeIdempotencyLockKey", lockKey);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        String lockKey = (String) request.getAttribute("activeIdempotencyLockKey");
        if (lockKey != null) {
            // Evict lock instantly on error so client can retry; keep or cache actual response payload in production setups
            if (ex != null || response.getStatus() >= 500) {
                idempotencyCache.evict(lockKey);
            } else {
                // On complete success, flag as fulfilled
                idempotencyCache.put(lockKey, "COMPLETED");
            }
        }
    }
}
