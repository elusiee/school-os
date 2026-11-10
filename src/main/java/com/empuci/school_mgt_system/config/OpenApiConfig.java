package com.empuci.school_mgt_system.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.servers.ServerVariable;
import io.swagger.v3.oas.models.servers.ServerVariables;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Configuration
public class OpenApiConfig {

    private static final String SCHOOL_SLUG = "schoolSlug";

    @Value("${app.portal.base-url}")
    private String publicBaseUrl;

    @Bean
    public OpenAPI baseOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("school_mgt_system API")
                        .version("1.0.0"))
                .addSecurityItem(new SecurityRequirement().addList("BearerAuth"))
                .components(new Components()
                        .addSecuritySchemes("BearerAuth", new SecurityScheme()
                                .name("BearerAuth")
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }

    // -----------------------------------------------------------------
    // Tenant group (needs schoolSlug)
    // -----------------------------------------------------------------
    @Bean
    public GroupedOpenApi tenantApi() {
        return GroupedOpenApi.builder()
                .group("tenant")
                .displayName("Tenant (School) API")
                .pathsToMatch("/{" + SCHOOL_SLUG + "}/**")
                .addOpenApiCustomizer(tenantInfoCustomizer())
                .addOpenApiCustomizer(stripSchoolSlugCustomizer())
                .build();
    }

    // -----------------------------------------------------------------
    // Platform group (no slug)
    // -----------------------------------------------------------------
    @Bean
    public GroupedOpenApi platformApi() {
        return GroupedOpenApi.builder()
                .group("platform")
                .displayName("Platform (Admin) API")
                .pathsToMatch(
                        "/api/v1/admin/**",
                        "/api/v1/auth/register",
                        "/api/v1/auth/forgot-password",
                        "/api/v1/auth/reset-password")
                .addOpenApiCustomizer(platformInfoCustomizer())
                .build();
    }

    // -----------------------------------------------------------------
    // Customizers — return type MUST be OpenApiCustomizer
    // -----------------------------------------------------------------

    private OpenApiCustomizer tenantInfoCustomizer() {
        return openApi -> {
            openApi.setInfo(new Info()
                    .title("Tenant API")
                    .version("1.0.0")
                    .description("""
                            Tenant-scoped school management endpoints.

                            Set the school slug using the **Servers** dropdown in the top-right.
                            It is substituted into `{schoolSlug}` in the server URL for every call.
                            """));

            ServerVariables variables = new ServerVariables();
            variables.addServerVariable(
                    SCHOOL_SLUG,
                    new ServerVariable()
                            ._default("greenfield-academy")
                            .description("School workspace slug, e.g. greenfield-academy"));

            openApi.setServers(List.of(
                    new Server()
                            .url(publicBaseUrl + "/{" + SCHOOL_SLUG + "}")
                            .description("Tenant server")
                            .variables(variables)));
        };
    }

    private OpenApiCustomizer platformInfoCustomizer() {
        return openApi -> {
            openApi.setInfo(new Info()
                    .title("Platform API")
                    .version("1.0.0")
                    .description("""
                            Platform administration and public bootstrap endpoints.
                            No tenant slug in the path.
                            """));
            openApi.setServers(List.of(
                    new Server()
                            .url(publicBaseUrl)
                            .description("Platform server")));
        };
    }

    private static OpenApiCustomizer stripSchoolSlugCustomizer() {
        return openApi -> {
            Paths paths = openApi.getPaths();
            if (paths == null || paths.isEmpty()) return;

            Map<String, PathItem> rewritten = new LinkedHashMap<>();
            paths.forEach((path, item) -> {
                String stripped = path.replaceFirst("^/\\{" + SCHOOL_SLUG + "\\}", "");
                rewritten.put(stripped.isEmpty() ? "/" : stripped, item);
            });

            paths.clear();
            rewritten.forEach(paths::addPathItem);
        };
    }

    @Bean
    public GroupedOpenApi webhooksApi() {
        return GroupedOpenApi.builder()
                .group("webhooks")
                .displayName("Webhooks")
                .pathsToMatch("/api/v1/auth/register")
                .addOpenApiCustomizer(openApi -> openApi.setServers(List.of(
                        new Server().url(publicBaseUrl).description("Public server"))))
                .build();
    }

    @Bean
    public GroupedOpenApi everythingApi() {
        return GroupedOpenApi.builder()
                .group("all")
                .displayName("Full API")
                .pathsToMatch("/**")
                .addOpenApiCustomizer(tenantInfoCustomizer())
                .addOpenApiCustomizer(stripSchoolSlugCustomizer())
                .build();
    }

    // -----------------------------------------------------------------
    // ZAP Scanner group (Hardcoded slug specifically for automated tools)
    // -----------------------------------------------------------------
    @Bean
    public GroupedOpenApi zapApi() {
        return GroupedOpenApi.builder()
                .group("zap-scan")
                .displayName("ZAP Security Scan API")
                .pathsToMatch("/**") // Matches everything, including platform and tenant endpoints
                .addOpenApiCustomizer(openApi -> {
                    openApi.setInfo(new Info()
                            .title("ZAP Scan Target API")
                            .version("1.0.0"));

                    // Force the base URL to compile with your chosen test slug directly
                    openApi.setServers(List.of(
                            new Server()
                                    .url(publicBaseUrl + "/greenfield-academy")
                                    .description("Active Security Testing Target Server")
                    ));
                })
                .addOpenApiCustomizer(stripSchoolSlugCustomizer()) // Cleans the /{schoolSlug} out of paths
                .build();
    }

}