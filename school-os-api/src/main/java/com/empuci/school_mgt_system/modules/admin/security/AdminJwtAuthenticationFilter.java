package com.empuci.school_mgt_system.modules.admin.security;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@Slf4j
public class AdminJwtAuthenticationFilter extends OncePerRequestFilter {

    private final AdminJwtService adminJwtService;
    private final AdminAuthorizationService authorizationService;

    public AdminJwtAuthenticationFilter(
            AdminJwtService adminJwtService,
            AdminAuthorizationService authorizationService
    ) {
        this.adminJwtService = adminJwtService;
        this.authorizationService = authorizationService;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7);

        try {
            Claims claims = adminJwtService.parseClaims(token);
            // Defensive isolation: discovery tokens must never become admin sessions.
            String tokenType = claims.get("typ", String.class);
            if ("school-discovery".equals(tokenType) || "school-selection".equals(tokenType)) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }
            UUID adminId = UUID.fromString(claims.getSubject());
            String email = claims.get("email", String.class);

            /*
             * Load CURRENT authorization from database/cache layer
             */
            Set<String> permissions = authorizationService.getAdminPermissions(adminId);
            List<GrantedAuthority> authorities = new ArrayList<>();

            /*
             * Permission authorities mapping
             */
            permissions.forEach(permission ->
                    authorities.add(new SimpleGrantedAuthority(permission))
            );

            AdminAuthenticatedUser principal = new AdminAuthenticatedUser(adminId, email);

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, authorities);

            authentication.setDetails(claims);
            SecurityContextHolder.getContext().setAuthentication(authentication);

        } catch (Exception ex) {
            SecurityContextHolder.clearContext();
            log.debug("JWT authentication rejected for path {} ({})", request.getRequestURI(), ex.getClass().getSimpleName());
        }

        // Fixed: Chain execution proceeds safely without clearing out the active authentication context early
        filterChain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        // Consolidated Skip mapping check handles auth paths cleanly
        String uri = request.getRequestURI();
        return uri.contains("/admin/auth/login")
                || uri.contains("/admin/auth/refresh")
                || uri.contains("/admin/auth/forgot-password")
                || uri.contains("/admin/auth/reset-password");
    }
}