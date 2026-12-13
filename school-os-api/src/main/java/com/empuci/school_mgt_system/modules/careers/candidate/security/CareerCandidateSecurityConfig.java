package com.empuci.school_mgt_system.modules.careers.candidate.security;

import com.empuci.school_mgt_system.security.RestAccessDeniedHandler;
import com.empuci.school_mgt_system.security.RestAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@RequiredArgsConstructor
public class CareerCandidateSecurityConfig {

    private final CareerCandidateJwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint restAuthenticationEntryPoint;
    private final RestAccessDeniedHandler restAccessDeniedHandler;
    private final CorsConfigurationSource corsConfigurationSource;

    @Bean
    @Order(0)
    public SecurityFilterChain careerCandidateSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/v1/careers/**")
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/careers/auth/register",
                                "/api/v1/careers/auth/verify-email",
                                "/api/v1/careers/auth/login",
                                "/api/v1/careers/auth/refresh",
                                "/api/v1/careers/auth/forgot-password",
                                "/api/v1/careers/auth/reset-password",
                                "/api/v1/careers/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/careers/public/**").permitAll()
                        .requestMatchers("/api/v1/careers/me/**").authenticated()
                        .anyRequest().denyAll()
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(restAuthenticationEntryPoint)
                        .accessDeniedHandler(restAccessDeniedHandler))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
