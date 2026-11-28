package com.empuci.school_mgt_system.common.portal;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Builds absolute URLs for email action buttons. Most links point to frontend
 * pages; the registration verification link targets the public backend callback
 * that redirects back to the tenant login page.
 */
@Slf4j
@Component
public class PortalUrlBuilder {

    @Value("${app.portal.base-url:http://localhost:5173}")
    private String portalBaseUrl;

    @Value("${app.admin.portal.base-url:http://localhost:5174}")
    private String adminPortalBaseUrl;

    @Value("${app.api.base-url:http://localhost:8080}")
    private String apiBaseUrl;

    @Value("${api.version:${app.api.version:v1}}")
    private String apiVersion;

    /**
     * Builds a clean absolute URL for a frontend page resource under a tenant slug.
     * e.g. "http://localhost:5173/greenfield-academy/attendance"
     */
    public String buildUrl(String slug, PortalPageResource resource, Object... pathArgs) {
        String base = cleanBaseUrl(portalBaseUrl);
        String formattedPath = (pathArgs != null && pathArgs.length > 0)
                ? String.format(resource.getPathTemplate(), pathArgs)
                : resource.getPathTemplate();

        if (slug == null || slug.isBlank()) {
            return base + ensureLeadingSlash(formattedPath);
        }

        String cleanSlug = slug.trim().replaceAll("^/+|/+$", "");
        String subPath = ensureLeadingSlash(formattedPath);
        if ("/".equals(subPath)) {
            return base + "/" + cleanSlug;
        }
        return base + "/" + cleanSlug + subPath;
    }

    /** Builds a URL under a tenant slug from a raw sub-path. */
    public String buildSchoolUrl(String slug, String subPath) {
        String base = cleanBaseUrl(portalBaseUrl);
        if (slug == null || slug.isBlank()) {
            return base + ensureLeadingSlash(subPath);
        }
        String cleanSlug = slug.trim().replaceAll("^/+|/+$", "");
        return base + "/" + cleanSlug + ensureLeadingSlash(subPath);
    }

    /**
     * Builds a URL for non-tenant administrative routes (such as platform admin login or reset).
     */
    public String buildAdminUrl(String subPath) {
        String base = cleanBaseUrl(adminPortalBaseUrl);
        return base + ensureLeadingSlash(subPath);
    }

    // Admin portal convenience methods (no tenant slug)
    public String getAdminLoginUrl() {
        return buildAdminUrl("/login");
    }

    public String getAdminForgotPasswordUrl() {
        return buildAdminUrl("/forgot-password");
    }

    public String getAdminResetPasswordUrl(String token) {
        return buildAdminUrl("/reset-password") + "?token=" + (token != null ? token : "");
    }

    public String getDashboardUrl(String slug) {
        return buildUrl(slug, PortalPageResource.DASHBOARD);
    }

    public String getLoginUrl(String slug) {
        return buildUrl(slug, PortalPageResource.LOGIN);
    }

    public String getResetPasswordUrl(String slug, String token) {
        return buildUrl(slug, PortalPageResource.RESET_PASSWORD, token != null ? token : "");
    }

    /**
     * Email confirmation is handled by the public backend callback, which redirects to the
     * school login page with a verified/expired status hint. This is intentionally not a
     * frontend page URL.
     */
    public String getVerifyEmailUrl(String slug, String rawToken) {
        String token = URLEncoder.encode(rawToken == null ? "" : rawToken, StandardCharsets.UTF_8);
        String path = "/api/" + apiVersion + "/auth/verify-email?token=" + token;
        if (slug == null || slug.isBlank()) {
            return cleanBaseUrl(apiBaseUrl) + path;
        }
        return cleanBaseUrl(apiBaseUrl) + "/" + slug.trim().replaceAll("^/+|/+$", "") + path;
    }

    public String getChildrenPortalUrl(String slug) {
        return buildUrl(slug, PortalPageResource.CHILDREN);
    }

    public String getStudentUrl(String slug, UUID studentId) {
        return studentId != null
                ? buildUrl(slug, PortalPageResource.STUDENT_PROFILE, studentId.toString())
                : buildUrl(slug, PortalPageResource.STUDENTS);
    }

    public String getAttendanceUrl(String slug) {
        return buildUrl(slug, PortalPageResource.ATTENDANCE);
    }

    public String getReportCardUrl(String slug) {
        return buildUrl(slug, PortalPageResource.REPORT_CARDS);
    }

    public String getBillsUrl(String slug) {
        return buildUrl(slug, PortalPageResource.BILLS);
    }

    public String getPaymentsUrl(String slug) {
        return buildUrl(slug, PortalPageResource.PAYMENTS);
    }

    public String getCalendarUrl(String slug) {
        return buildUrl(slug, PortalPageResource.CALENDAR);
    }

    public String getNotificationsUrl(String slug) {
        return buildUrl(slug, PortalPageResource.NOTIFICATIONS);
    }

    public String getSettingsUrl(String slug) {
        String base = cleanBaseUrl(portalBaseUrl);
        String cleanSlug = slug.trim().replaceAll("^/+|/+$", "");
        return base + "/" + cleanSlug + "/settings/organization";
    }

    public String getBaseUrl() {
        return cleanBaseUrl(portalBaseUrl);
    }

    private String cleanBaseUrl(String url) {
        if (url == null || url.isBlank()) return "http://localhost:5173";
        return url.trim().replaceAll("/+$", "");
    }

    private String ensureLeadingSlash(String path) {
        if (path == null || path.isBlank()) return "/";
        return path.startsWith("/") ? path : "/" + path;
    }
}
