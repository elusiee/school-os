
package com.empuci.school_mgt_system.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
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
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.parameters.Parameter;

import java.util.ArrayList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Configuration
public class OpenApiConfig {

    private static final String SCHOOL_SLUG = "schoolSlug";
    private static final String BEARER_AUTH = "BearerAuth";
    private static final String DEFAULT_TEST_SCHOOL = "greenfield-academy";

    @Value("${app.portal.base-url}")
    private String publicBaseUrl;

    @Value("${api.version:v1}")
    private String apiVersion;

    // -----------------------------------------------------------------
    // Base OpenAPI configuration
    // -----------------------------------------------------------------

    @Bean
    public OpenAPI baseOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("School Management System API")
                        .version("1.0.0"))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH,
                                new SecurityScheme()
                                        .name(BEARER_AUTH)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")));
    }

    // -----------------------------------------------------------------
    // 1. Tenant API — Swagger UI
    //
    // Actual routes:
    // /{schoolSlug}/api/{version}/...
    //
    // Swagger server substitutes schoolSlug.
    // -----------------------------------------------------------------

    @Bean
    public GroupedOpenApi tenantApi() {
        return GroupedOpenApi.builder()
                .group("tenant")
                .displayName("Tenant (School) API")
                .pathsToMatch(tenantPathPattern())
                .addOpenApiCustomizer(tenantCustomizer())
                .build();
    }

    // -----------------------------------------------------------------
    // 2. Platform API — Swagger UI
    //
    // Actual routes:
    // /api/{version}/admin/...
    // -----------------------------------------------------------------

    @Bean
    public GroupedOpenApi platformApi() {
        return GroupedOpenApi.builder()
                .group("platform")
                .displayName("Platform (Admin) API")
                .pathsToMatch(adminPathPattern())
                .addOpenApiCustomizer(platformCustomizer())
                .build();
    }

    // -----------------------------------------------------------------
    // 3. ZAP Public API
    //
    // Includes unprefixed application API routes:
    // /api/{version}/...
    //
    // Explicitly excludes:
    // /api/{version}/admin/...
    //
    // Does not apply global Bearer authentication.
    // Operation-level security annotations remain intact.
    // -----------------------------------------------------------------

    @Bean
    public GroupedOpenApi zapPublicApi() {
        return GroupedOpenApi.builder()
                .group("zap-public")
                .displayName("ZAP - Public API")
                .pathsToMatch(publicApiPathPattern())
                .addOpenApiCustomizer(openApi -> {
                    openApi.setInfo(new Info()
                            .title("ZAP Public API")
                            .version("1.0.0")
                            .description("""
                                    Unprefixed public application endpoints.

                                    Includes authentication, public configuration,
                                    public legal endpoints and other unprefixed
                                    application API routes.

                                    Platform administration endpoints are excluded.
                                    """));

                    // Public endpoints do not inherit global Bearer security.
                    // Individual operations can still declare security.

                    openApi.setServers(List.of(
                            new Server()
                                    .url(normalizedBaseUrl())
                                    .description("Public API server")
                    ));

                    // Defensive exclusion of platform-admin endpoints.
                    excludeAdminEndpoints(openApi);
                })
                .build();
    }

    // -----------------------------------------------------------------
    // 4. ZAP Tenant API
    //
    // Includes all school-scoped API routes:
    // /{schoolSlug}/api/{version}/...
    //
    // Uses a fixed test-school slug for automated scanning.
    // -----------------------------------------------------------------



    @Bean
    public GroupedOpenApi zapTenantApi() {
        return GroupedOpenApi.builder()
                .group("zap-tenant")
                .displayName("ZAP - Tenant (School) API")
                .pathsToMatch(tenantPathPattern())
                .addOpenApiCustomizer(openApi -> {
                    openApi.setInfo(new Info()
                            .title("ZAP Tenant API")
                            .version("1.0.0")
                            .description("""
                                School-scoped endpoints for automated
                                security testing.

                                The server uses the configured test school:
                                greenfield-academy.

                                Platform administration endpoints are excluded.
                                """));

                    openApi.setServers(List.of(
                            new Server()
                                    .url(normalizedBaseUrl() + "/" + DEFAULT_TEST_SCHOOL)
                                    .description("ZAP Tenant Security Testing Server")
                    ));

                    // Require JWT authentication by default.
                    openApi.setSecurity(List.of(
                            new SecurityRequirement().addList(BEARER_AUTH)
                    ));

                    // Remove the school slug from paths and their parameters.
                    stripSchoolSlug(openApi);

                    // Match the actual public endpoints in SecurityConfig.
                    markTenantPublicOperations(openApi);
                })
                .build();
    }



    // -----------------------------------------------------------------
    // Shared Swagger customizers
    // -----------------------------------------------------------------

    private OpenApiCustomizer tenantCustomizer() {
        return openApi -> {
            openApi.setInfo(new Info()
                    .title("Tenant API")
                    .version("1.0.0")
                    .description("""
                            Tenant-scoped school management endpoints.

                            Select the school slug using the Servers dropdown.
                            """));

            ServerVariables variables = new ServerVariables();

            variables.addServerVariable(
                    SCHOOL_SLUG,
                    new ServerVariable()
                            ._default(DEFAULT_TEST_SCHOOL)
                            .description("School workspace slug")
            );

            openApi.setServers(List.of(
                    new Server()
                            .url(normalizedBaseUrl() + "/{" + SCHOOL_SLUG + "}")
                            .description("Tenant server")
                            .variables(variables)
            ));

            openApi.setSecurity(List.of(
                    new SecurityRequirement().addList(BEARER_AUTH)
            ));

            stripSchoolSlug(openApi);
        };
    }

    private OpenApiCustomizer platformCustomizer() {
        return openApi -> {
            openApi.setInfo(new Info()
                    .title("Platform Administration API")
                    .version("1.0.0")
                    .description("Platform administration endpoints."));

            openApi.setServers(List.of(
                    new Server()
                            .url(normalizedBaseUrl())
                            .description("Platform server")
            ));

            openApi.setSecurity(List.of(
                    new SecurityRequirement().addList(BEARER_AUTH)
            ));
        };
    }

    // -----------------------------------------------------------------
    // Path patterns
    // -----------------------------------------------------------------

    private String tenantPathPattern() {
        return "/{" + SCHOOL_SLUG + "}/api/" + apiVersion + "/**";
    }

    private String adminPathPattern() {
        return "/api/" + apiVersion + "/admin/**";
    }

    private String publicApiPathPattern() {
        return "/api/" + apiVersion + "/**";
    }

    // -----------------------------------------------------------------
    // Path filtering
    // -----------------------------------------------------------------

    /**
     * Removes the school slug from tenant paths.
     *
     * Example:
     * /{schoolSlug}/api/v1/students
     *
     * Becomes:
     * /api/v1/students
     *
     * The server URL already contains the actual school slug.
     */

    /**
     * Removes the school slug from tenant paths and removes the
     * corresponding generated schoolSlug path parameters.
     *
     * Example:
     * /{schoolSlug}/api/v1/students
     * becomes:
     * /api/v1/students
     */
    private static void stripSchoolSlug(OpenAPI openApi) {
        Paths paths = openApi.getPaths();

        if (paths == null || paths.isEmpty()) {
            return;
        }

        Map<String, PathItem> rewritten = new LinkedHashMap<>();

        paths.forEach((path, item) -> {

            // Remove schoolSlug from path-level parameters.
            if (item.getParameters() != null) {
                item.getParameters().removeIf(
                        OpenApiConfig::isSchoolSlugParameter
                );
            }

            // Remove schoolSlug from operation-level parameters.
            item.readOperations().forEach(operation -> {
                if (operation.getParameters() != null) {
                    operation.getParameters().removeIf(
                            OpenApiConfig::isSchoolSlugParameter
                    );
                }
            });

            String stripped = path.replaceFirst(
                    "^/\\{" + SCHOOL_SLUG + "\\}",
                    ""
            );

            rewritten.put(stripped.isEmpty() ? "/" : stripped, item);
        });

        Paths newPaths = new Paths();
        rewritten.forEach(newPaths::addPathItem);

        openApi.setPaths(newPaths);
    }

    private static boolean isSchoolSlugParameter(Parameter parameter) {
        return SCHOOL_SLUG.equals(parameter.getName())
                && "path".equals(parameter.getIn());
    }

    /**
     * Overrides global JWT security for tenant endpoints that
     * SecurityConfig explicitly permits without authentication.
     */
    private void markTenantPublicOperations(OpenAPI openApi) {

        String apiPrefix = "/api/" + apiVersion;

        // Login does not require an existing access token.
        markOperationPublic(
                openApi,
                apiPrefix + "/auth/login",
                "POST"
        );

        // Refresh uses the refresh token in its request body.
        markOperationPublic(
                openApi,
                apiPrefix + "/auth/refresh-token",
                "POST"
        );

        // School branding logo is public for the login screen.
        markOperationPublic(
                openApi,
                apiPrefix + "/auth/branding/logo",
                "GET"
        );

        // Email verification callback is public and redirects to the login page.
        markOperationPublic(
                openApi,
                apiPrefix + "/auth/verify-email",
                "GET"
        );

        // Paystack webhook is explicitly permitted by Spring Security.
        PathItem webhook = openApi.getPaths().get(
                apiPrefix + "/finance/webhooks/paystack"
        );

        if (webhook != null) {
            webhook.readOperations().forEach(
                    operation -> operation.setSecurity(new ArrayList<>())
            );
        }

        // Subscription webhooks are server-to-server and signature-verified.
        openApi.getPaths().entrySet().stream()
                .filter(entry -> entry.getKey().contains("/public/billing/webhooks/"))
                .forEach(entry -> entry.getValue().readOperations().forEach(
                        operation -> operation.setSecurity(new ArrayList<>())));
    }

    private static void markOperationPublic(
            OpenAPI openApi,
            String path,
            String method
    ) {
        PathItem pathItem = openApi.getPaths().get(path);

        if (pathItem == null) {
            return;
        }

        Operation operation = switch (method) {
            case "GET" -> pathItem.getGet();
            case "POST" -> pathItem.getPost();
            case "PUT" -> pathItem.getPut();
            case "PATCH" -> pathItem.getPatch();
            case "DELETE" -> pathItem.getDelete();
            default -> null;
        };

        if (operation != null) {
            // Empty operation-level security overrides global security.
            operation.setSecurity(new ArrayList<>());
        }
    }


    /**
     * Prevents platform administration routes from appearing
     * in the public ZAP specification.
     */
    private void excludeAdminEndpoints(OpenAPI openApi) {
        Paths paths = openApi.getPaths();

        if (paths == null || paths.isEmpty()) {
            return;
        }

        String adminPrefix = "/api/" + apiVersion + "/admin";

        paths.entrySet().removeIf(entry -> {
            String path = entry.getKey();

            return path.equals(adminPrefix)
                    || path.startsWith(adminPrefix + "/");
        });
    }

    // -----------------------------------------------------------------
    // Server URL normalization
    // -----------------------------------------------------------------

    private String normalizedBaseUrl() {
        return publicBaseUrl.replaceAll("/+$", "");
    }
}
