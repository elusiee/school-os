package com.empuci.school_mgt_system.config;

import com.empuci.school_mgt_system.modules.identity.controller.AuthController;
import com.empuci.school_mgt_system.modules.identity.controller.SchoolDiscoveryController;
import com.empuci.school_mgt_system.security.BranchInterceptor;
import com.empuci.school_mgt_system.security.IdempotencyInterceptor;
import com.empuci.school_mgt_system.security.RateLimitingInterceptor;
import com.empuci.school_mgt_system.security.RecruitmentScopeInterceptor;
import com.empuci.school_mgt_system.security.TenantInterceptor;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

@Slf4j
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Getter
    private static String apiVersion;

    // Use setter injection to set the static field safely
    @Value("${api.version:v1}")
    public void setApiVersion(String version) {
        WebConfig.apiVersion = version;
    }

    // 1. Inject the configured origins as an array
    @Value("${app.cors.allowed-origins}")
    private String[] allowedOrigins;

    @PostConstruct
    public void verifyActiveGatewayOnBoot() {
        log.info("========== WEB CONFIG CHECK ==========");
        log.info("The actual api version loaded by the JVM is: [{}]", apiVersion);
        // Use Arrays.toString() to safely print the array contents
        log.info("The actual allowed origins loaded by the JVM is: {}", java.util.Arrays.toString(allowedOrigins));
        log.info("================================================");
    }


    private final TenantInterceptor tenantInterceptor;
    private final BranchInterceptor branchInterceptor;
    private final IdempotencyInterceptor idempotencyInterceptor;
    private final RateLimitingInterceptor rateLimitingInterceptor;

    // Inject via constructor
    public WebConfig(
            TenantInterceptor tenantInterceptor,
            BranchInterceptor branchInterceptor,
            IdempotencyInterceptor idempotencyInterceptor,
            RateLimitingInterceptor rateLimitingInterceptor
    ) {
        this.tenantInterceptor = tenantInterceptor;
        this.branchInterceptor = branchInterceptor;
        this.idempotencyInterceptor = idempotencyInterceptor;
        this.rateLimitingInterceptor = rateLimitingInterceptor;
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        // Safe context building evaluating the dynamic variable after injection
        configurer.addPathPrefix(
                "/{schoolSlug}/api/" + apiVersion,
                HandlerTypePredicate.forAnnotation(org.springframework.web.bind.annotation.RestController.class)
                        .and(controllerType -> !AuthController.class.isAssignableFrom(controllerType))
                        .and(controllerType -> !SchoolDiscoveryController.class.isAssignableFrom(controllerType))
                        .and(controllerType -> !isAdminController(controllerType))
                        .and(controllerType -> !isPublicLegalController(controllerType))
                        .and(controllerType -> !isPublicWebsiteController(controllerType))
                        .and(controllerType -> !isCareersController(controllerType))
                        .and(controllerType -> !isSubscriptionWebhookController(controllerType))
                        .and(controllerType -> !isSpringDocController(controllerType))
        );

        // Tier B: Admin controllers -> /api/v1/admin/... (no schoolSlug)
        configurer.addPathPrefix(
                "/api/" + apiVersion + "/admin",
                HandlerTypePredicate.forBasePackage(
                        "com.empuci.school_mgt_system.modules.admin"
                )
        );
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Base interceptor context matching pattern dynamically assigned
        String apiPattern = "/**/api/" + apiVersion + "/**";
        String adminPath    = "/api/" + apiVersion + "/admin/**";
        String adminDeep    = "/**/api/" + apiVersion + "/admin/**";

        // Tier 1: Protect infrastructure resources immediately
        registry.addInterceptor(rateLimitingInterceptor)
                .addPathPatterns(apiPattern)
                .addPathPatterns(adminPath);

        // Tier 2: Check duplicate payload keys before processing transactional mappings
        registry.addInterceptor(idempotencyInterceptor)
                .addPathPatterns(apiPattern)
                .addPathPatterns(adminPath);

        // Tier 3: Tenant boundary intercepts first to configure basic organization scopes
        registry.addInterceptor(tenantInterceptor)
                .addPathPatterns(apiPattern)
                .excludePathPatterns(
                        "/api/" + apiVersion + "/auth/register",
                        "/api/"+ apiVersion +"/public/config",
                        "/api/"+ apiVersion +"/public/schools/resolve",
                        "/**/api/" + apiVersion + "/auth/**",
                        "/api/" + apiVersion + "/careers/**",
                        "/**/api/" + apiVersion + "/finance/webhooks/paystack",
                        "/**/api/" + apiVersion + "/v3/api-docs/**",
                        "/**/api/" + apiVersion + "/swagger-ui/**",
                        "/api/" + apiVersion + "/public/legal/**",
                        "/api/" + apiVersion + "/public/website/**",
                        "/**/api/" + apiVersion + "/public/timetable",
                        "/**/api/" + apiVersion + "/public/assessments",
                        "/**/api/" + apiVersion + "/public/forms/**",
                        "/api/" + apiVersion + "/public/billing/webhooks/**",
                        "/**/api/" + apiVersion + "/public/billing/webhooks/**",
                        adminPath,
                        adminDeep
                );

        // Tier 4: Branch interceptor handles branch-scoped checks
        registry.addInterceptor(branchInterceptor)
                .addPathPatterns(apiPattern)
                .excludePathPatterns(
                        "/api/" + apiVersion + "/auth/register",
                        "/api/"+ apiVersion +"/public/config",
                        "/api/"+ apiVersion +"/public/schools/resolve",
                        "/**/api/" + apiVersion + "/auth/**",
                        "/api/" + apiVersion + "/careers/**",
                        "/**/api/" + apiVersion + "/v3/api-docs/**",
                        "/**/api/" + apiVersion + "/swagger-ui/**",
                        "/**/api/" + apiVersion + "/grading/results/**",
                        "/**/api/" + apiVersion + "/finance/webhooks/**",
                        "/**/api/" + apiVersion + "/organizations/me",
                        "/**/api/" + apiVersion + "/branches",
                        "/**/api/" + apiVersion + "/parents/me/children",
                        "/**/api/" + apiVersion + "/parents/me/children/**",
                        "/**/api/" + apiVersion + "/parents/me/assignments",
                        "/**/api/" + apiVersion + "/parents/me/assignments/**",
                        "/**/api/" + apiVersion + "/parents/me/hostel",
                        "/**/api/" + apiVersion + "/parents/me/hostel/**",
                        "/**/api/" + apiVersion + "/parents/me/transport",
                        "/**/api/" + apiVersion + "/parents/me/transport/**",
                        "/api/" + apiVersion + "/public/legal/**",
                        "/api/" + apiVersion + "/public/website/**",
                        "/**/api/" + apiVersion + "/public/timetable",
                        "/**/api/" + apiVersion + "/public/assessments",
                        "/**/api/" + apiVersion + "/public/assessment-device-client/**",
                        "/**/api/" + apiVersion + "/public/assessment-attempts/**",
                        "/**/api/" + apiVersion + "/public/forms/**",
                        "/**/api/" + apiVersion + "/children/**",
                        "/api/" + apiVersion + "/public/billing/webhooks/**",
                        "/**/api/" + apiVersion + "/public/billing/webhooks/**",
                        adminPath,
                        adminDeep
                );

        // Tier 5: recruitment scope must be explicit. Registered after the branch
        // interceptor so it can reject ALL_CAMPUSES combined with an active branch.
        registry.addInterceptor(new RecruitmentScopeInterceptor())
                .addPathPatterns("/**/api/" + apiVersion + "/careers/recruitment/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**") // Apply to every endpoint across the application
                .allowedOriginPatterns(allowedOrigins) // Whitelist your Next.js local development node server
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*") // Accept all incoming custom context headers like X-Active-Branch
                .exposedHeaders("Authorization", "X-Active-Branch", "X-Idempotency-Key") // Expose headers back to Axios
                .allowCredentials(true)
                .maxAge(3600); // Cache pre-flight pre-request responses for 1 hour
    }

    /** Helper so the predicate stays readable. */
    private static boolean isAdminController(Class<?> type) {
        return type.getPackageName()
                .startsWith("com.empuci.school_mgt_system.modules.admin");
    }

    private static boolean isPublicLegalController(Class<?> type) {
        return type.getPackageName()
                .startsWith("com.empuci.school_mgt_system.modules.legal.publicapi");
    }

    /** Public website CMS is platform-wide (no school slug/tenant context). */
    private static boolean isPublicWebsiteController(Class<?> type) {
        return type.getPackageName()
                .startsWith("com.empuci.school_mgt_system.modules.websitecms.publicapi");
    }

    /** Subscription webhooks are server-to-server and must keep their absolute public path. */
    private static boolean isSubscriptionWebhookController(Class<?> type) {
        return "SubscriptionWebhookController".equals(type.getSimpleName());
    }

    /** Excludes springdoc's own @RestController beans from the tenant-prefix mechanism. */
    private static boolean isSpringDocController(Class<?> type) {
        return type.getPackageName().startsWith("org.springdoc");
    }

    /** Global careers endpoints without school slug/tenant context (candidate auth + public vacancy discovery). */
    private static boolean isCareersController(Class<?> type) {
        return type.getPackageName().startsWith("com.empuci.school_mgt_system.modules.careers.candidate")
                || type.getPackageName().startsWith("com.empuci.school_mgt_system.modules.careers.vacancy.publicapi");
    }

}
