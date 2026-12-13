package com.empuci.school_mgt_system.config;

import com.empuci.school_mgt_system.modules.admin.security.AdminJwtAuthenticationFilter;
import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidateJwtAuthenticationFilter;
import com.empuci.school_mgt_system.security.JwtAuthenticationFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FilterRegistrationConfig {

    /**
     * Prevent Spring Boot from auto-registering the tenant JwtAuthenticationFilter
     * as a global servlet filter. It should only run inside the tenant SecurityFilterChain.
     */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> disableTenantJwtAutoRegistration(
            JwtAuthenticationFilter filter
    ) {
        FilterRegistrationBean<JwtAuthenticationFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }

    @Bean
    public FilterRegistrationBean<AdminJwtAuthenticationFilter> disableAdminJwtAutoRegistration(
            AdminJwtAuthenticationFilter filter
    ) {
        FilterRegistrationBean<AdminJwtAuthenticationFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }

    @Bean
    public FilterRegistrationBean<CareerCandidateJwtAuthenticationFilter> disableCareerCandidateJwtAutoRegistration(
            CareerCandidateJwtAuthenticationFilter filter
    ) {
        FilterRegistrationBean<CareerCandidateJwtAuthenticationFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }
}
