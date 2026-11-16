package com.empuci.school_mgt_system.modules.organization.dto.request;

import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * Typed schema for organizations.branding_config.
 * <p>
 * Security: @JsonIgnoreProperties(ignoreUnknown = false) causes Jackson to fail
 * deserialization on any unknown key. This blocks mass-assignment of arbitrary
 * properties into the JSONB column (e.g. {"John Doe": "John Doe"}).
 * <p>
 * All fields are optional — clients send partial updates via PATCH and the
 * service layer merges non-null fields into the existing config.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record BrandingConfig(
        @Valid ThemeConfig theme,
        @Valid AssetsConfig assets,
        @Valid LayoutConfig layout,
        @Valid PortalConfig portal,
        @Valid SchoolConfig school,
        @Valid DocumentsConfig documents,
        @Valid TypographyConfig typography,
        @Valid LocalizationConfig localization,
        @Valid AdmissionConfig admissionConfig
) {

    // ----------------------------------------------------------------
    // theme
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record ThemeConfig(
            @Pattern(regexp = "^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$",
                    message = "accentColor must be a hex color (#RGB, #RRGGBB or #RRGGBBAA)")
            String accentColor,

            @Pattern(regexp = "^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$",
                    message = "primaryColor must be a hex color")
            String primaryColor,

            @Pattern(regexp = "^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$",
                    message = "sidebarColor must be a hex color")
            String sidebarColor,

            @Pattern(regexp = "^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$",
                    message = "secondaryColor must be a hex color")
            String secondaryColor,

            @Pattern(regexp = "^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$",
                    message = "backgroundColor must be a hex color")
            String backgroundColor
    ) {}

    // ----------------------------------------------------------------
    // assets
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record AssetsConfig(
            @Size(max = 500)
            String logo,          // asset URL or ID; nullable

            @Size(max = 500)
            String favicon,       // asset URL or ID; nullable

            @Size(max = 100)
            String watermark
    ) {}

    // ----------------------------------------------------------------
    // layout
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record LayoutConfig(
            @Valid SidebarConfig sidebar
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SidebarConfig(
            @Pattern(regexp = "^(left|right)$",
                    message = "sidebar.position must be 'left' or 'right'")
            String position,

            Boolean collapsible
    ) {}

    // ----------------------------------------------------------------
    // portal
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record PortalConfig(
            Boolean showSchoolBranding
    ) {}

    // ----------------------------------------------------------------
    // school
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record SchoolConfig(
            @Size(min = 1, max = 200)
            String name,

            @Size(max = 500)
            String motto,

            @Size(max = 20)
            String shortName
    ) {}

    // ----------------------------------------------------------------
    // documents
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record DocumentsConfig(
            @Valid ReportCardConfig reportCard
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record ReportCardConfig(
            Boolean showLogo,
            Boolean showWatermark,
            Boolean showSchoolMotto
    ) {}

    // ----------------------------------------------------------------
    // typography
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record TypographyConfig(
            @Size(min = 1, max = 100)
            @Pattern(regexp = "^[A-Za-z0-9 ,'\\-]+$",
                    message = "fontFamily may only contain letters, digits, spaces, hyphens, commas and apostrophes")
            String fontFamily
    ) {}

    // ----------------------------------------------------------------
    // localization
    // ----------------------------------------------------------------
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record LocalizationConfig(
            @Pattern(regexp = "^[a-z]{2,3}(?:-[A-Z][a-z]{3})?(?:-[A-Z]{2})?$",
                    message = "locale must be a BCP-47 tag like 'en', 'en-US' or 'zh-Hant-TW'")
            String locale,

            @Pattern(regexp = "^[A-Z]{3}$",
                    message = "currency must be an ISO 4217 code (3 uppercase letters)")
            String currency,

            @Size(min = 1, max = 100)   // real IANA tz names can contain '/', '_', '+' and digits
            String timezone,

            @Pattern(regexp = "^(DD/MM/YYYY|MM/DD/YYYY|YYYY-MM-DD|DD-MM-YYYY|DD\\.MM\\.YYYY)$",
                    message = "dateFormat must be one of: DD/MM/YYYY, MM/DD/YYYY, YYYY-MM-DD, DD-MM-YYYY, DD.MM.YYYY")
            String dateFormat,

            @Pattern(regexp = "^(12-hour|24-hour)$",
                    message = "timeFormat must be '12-hour' or '24-hour'")
            String timeFormat,

            @Size(min = 1, max = 3)
            String currencySymbol
    ) {}

    // ----------------------------------------------------------------
    // admissionConfig
    // ----------------------------------------------------------------
//    @JsonIgnoreProperties(ignoreUnknown = false)
//    public record AdmissionConfig(
//            @Size(max = 200)
//            @Pattern(regexp = "^[A-Z0-9{}_\\-/ ]+$",
//                    message = "format may only contain uppercase letters, digits, braces and a few punctuation characters")
//            String format,
//
//            @Size(max = 10)
//            @Pattern(regexp = "^[A-Z0-9]*$",
//                    message = "prefix may only contain uppercase letters and digits")
//            String prefix,
//
//            Boolean enabled,
//
//            @Size(max = 2)
//            String separator,
//
//            @Min(value = 1, message = "paddingLength must be at least 1")
//            @Max(value = 10, message = "paddingLength must be at most 10")
//            Integer paddingLength,
//
//            @Pattern(regexp = "^(YEARLY|TERMLY|MONTHLY|NEVER)$",
//                    message = "sequenceReset must be one of YEARLY, TERMLY, MONTHLY, NEVER")
//            String sequenceReset,
//
//            @Min(0)
//            @Max(9_999_999)
//            Integer currentSequenceCounter,
//
//            @Min(2000)
//            @Max(2100)
//            Integer lastSequenceYear
//    ) {}
}