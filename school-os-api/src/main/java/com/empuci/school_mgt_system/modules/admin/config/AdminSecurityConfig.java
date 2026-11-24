package com.empuci.school_mgt_system.modules.admin.config;

import com.empuci.school_mgt_system.modules.admin.security.AdminAccessDeniedHandler;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthEntryPoint;
import com.empuci.school_mgt_system.modules.admin.security.AdminJwtAuthenticationFilter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@Slf4j
public class AdminSecurityConfig {

    private final AdminJwtAuthenticationFilter jwtAuthenticationFilter;
    private final AdminAccessDeniedHandler adminAccessDeniedHandler;
    private final AdminAuthEntryPoint adminAuthEntryPoint;
    private final CorsConfigurationSource corsConfigurationSource;

    @Value("${api.version:v1}")
    private String apiVersion;

    public AdminSecurityConfig(
            AdminJwtAuthenticationFilter jwtAuthenticationFilter,
            AdminAuthEntryPoint adminAuthEntryPoint,
            AdminAccessDeniedHandler adminAccessDeniedHandler,
            CorsConfigurationSource corsConfigurationSource
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.adminAuthEntryPoint = adminAuthEntryPoint;
        this.adminAccessDeniedHandler = adminAccessDeniedHandler;
        this.corsConfigurationSource = corsConfigurationSource;
    }

    /**
     * Order(1) so this chain is evaluated BEFORE the tenant/user chain.
     * securityMatcher scopes it strictly to /api/v1/admin/**.
     *
     * Chain responsibility: coarse-grained access only.
     *  - Public auth surface  -> permitAll
     *  - Everything else      -> authenticated
     *
     * Fine-grained rules (roles, permission codes) live on controllers/services
     * via @PreAuthorize — never on this chain.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain adminSecurityFilterChain(HttpSecurity http) throws Exception {

        final String adminBase            = "/api/" + apiVersion + "/admin";
        final String adminAll             = adminBase + "/**";

        final String adminLogin           = adminBase + "/auth/login";
        final String adminTwoFactorLogin  = adminBase + "/auth/2fa/login";
        final String adminRefresh         = adminBase + "/auth/refresh-token";
        final String adminForgotPassword  = adminBase + "/auth/forgot-password";
        final String adminResetPassword   = adminBase + "/auth/reset-password";
        final String adminPasswordResetAll = adminBase + "/auth/password-reset/**";

        log.info("Registering ADMIN security chain for [{}]", adminAll);

        http
                .securityMatcher(adminAll)
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth
                        // 1. CORS preflight for everything under /admin
                        .requestMatchers(HttpMethod.OPTIONS, adminAll).permitAll()

                        // 2. Public auth surface (login, token refresh, forgot/reset password)
                        .requestMatchers(
                                adminLogin,
                                adminTwoFactorLogin,
                                adminRefresh,
                                adminForgotPassword,
                                adminResetPassword,
                                adminPasswordResetAll
                        ).permitAll()

                        // 3. Everything else under /admin requires a valid admin token.
                        //    The controller decides what the admin is allowed to DO
                        //    (change-password, me, list-admins, etc.) via @PreAuthorize.
                        .requestMatchers(adminAll).authenticated()
                )

                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(adminAuthEntryPoint)     // 401
                        .accessDeniedHandler(adminAccessDeniedHandler)     // 403
                )

                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}