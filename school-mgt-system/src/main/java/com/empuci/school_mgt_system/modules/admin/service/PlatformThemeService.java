package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformThemeRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformSetting;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformSettingRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Single source of truth for global (platform-wide) branding.
 * The theme is stored as non-sensitive JSON in platform_settings[PLATFORM_THEME].
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformThemeService {

    public static final String KEY_PLATFORM_THEME = "PLATFORM_THEME";

    public static final PlatformThemeResponse DEFAULT_THEME = new PlatformThemeResponse(
            "School OS",
            "#039C88",
            "#f59e0b",
            "#10b981",
            "#F4FAF9",
            "#ffffff",
            "Bricolage Grotesque"
    );

    private static final Pattern HEX_COLOR =
            Pattern.compile("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");

    private static final Set<String> ALLOWED_FONTS = Set.of(
            "Bricolage Grotesque", "Inter", "System default", "Georgia", "Verdana", "Trebuchet MS"
    );

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PlatformSettingRepository settingRepository;

    /**
     * Cached public read. Must be called from outside this class for the
     * {@code @Cacheable} proxy to apply.
     */
    @Cacheable(value = "platformTheme", key = "'theme'")
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformThemeResponse getTheme() {
        return readTheme();
    }

    /**
     * Validates and persists a complete theme update. Null fields are treated
     * as "keep the current value"; invalid colors, names or fonts are rejected.
     */
    @CacheEvict(value = "platformTheme", allEntries = true)
    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformThemeResponse updateTheme(PlatformThemeRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Platform theme request is required");
        }

        PlatformThemeResponse current = readTheme();
        PlatformThemeResponse updated = new PlatformThemeResponse(
                request.productName() != null
                        ? sanitizeProductName(request.productName()) : current.productName(),
                request.primaryColor() != null
                        ? validateColor(request.primaryColor(), "primaryColor") : current.primaryColor(),
                request.accentColor() != null
                        ? validateColor(request.accentColor(), "accentColor") : current.accentColor(),
                request.secondaryColor() != null
                        ? validateColor(request.secondaryColor(), "secondaryColor") : current.secondaryColor(),
                request.backgroundColor() != null
                        ? validateColor(request.backgroundColor(), "backgroundColor") : current.backgroundColor(),
                request.sidebarColor() != null
                        ? validateColor(request.sidebarColor(), "sidebarColor") : current.sidebarColor(),
                request.fontFamily() != null
                        ? validateFont(request.fontFamily()) : current.fontFamily()
        );

        PlatformSetting setting = settingRepository.findById(KEY_PLATFORM_THEME)
                .orElseGet(() -> PlatformSetting.builder()
                        .settingKey(KEY_PLATFORM_THEME)
                        .build());
        setting.setSettingValue(writeJson(updated));
        setting.setIsSensitive(false);
        setting.setDescription("Platform theme configuration (JSON, non-sensitive)");
        settingRepository.save(setting);

        return updated;
    }

    private PlatformThemeResponse readTheme() {
        Optional<PlatformSetting> stored = settingRepository.findById(KEY_PLATFORM_THEME);
        if (stored.isEmpty() || stored.get().getSettingValue() == null
                || stored.get().getSettingValue().isBlank()) {
            return DEFAULT_THEME;
        }

        try {
            PlatformThemeResponse raw = MAPPER.readValue(stored.get().getSettingValue(), PlatformThemeResponse.class);
            return new PlatformThemeResponse(
                    coerce(raw.productName(), DEFAULT_THEME.productName(), PlatformThemeService::sanitizeProductName),
                    coerce(raw.primaryColor(), DEFAULT_THEME.primaryColor(),
                            value -> validateColor(value, "primaryColor")),
                    coerce(raw.accentColor(), DEFAULT_THEME.accentColor(),
                            value -> validateColor(value, "accentColor")),
                    coerce(raw.secondaryColor(), DEFAULT_THEME.secondaryColor(),
                            value -> validateColor(value, "secondaryColor")),
                    coerce(raw.backgroundColor(), DEFAULT_THEME.backgroundColor(),
                            value -> validateColor(value, "backgroundColor")),
                    coerce(raw.sidebarColor(), DEFAULT_THEME.sidebarColor(),
                            value -> validateColor(value, "sidebarColor")),
                    coerce(raw.fontFamily(), DEFAULT_THEME.fontFamily(), PlatformThemeService::validateFont)
            );
        } catch (Exception ex) {
            log.warn("Stored {} is invalid; falling back to platform theme defaults", KEY_PLATFORM_THEME, ex);
            return DEFAULT_THEME;
        }
    }

    private static String sanitizeProductName(String value) {
        if (value == null) {
            throw new IllegalArgumentException("productName is required");
        }
        String sanitized = value.trim()
                .replaceAll("[\\p{Cntrl}]", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (sanitized.isEmpty() || sanitized.length() > 80) {
            throw new IllegalArgumentException("productName must contain 1 to 80 characters");
        }
        return sanitized;
    }

    private static String validateColor(String value, String fieldName) {
        if (value == null || !HEX_COLOR.matcher(value.trim()).matches()) {
            throw new IllegalArgumentException(fieldName + " must be a hex color (#RGB, #RRGGBB or #RRGGBBAA)");
        }
        return value.trim();
    }

    private static String validateFont(String value) {
        if (value == null || !ALLOWED_FONTS.contains(value.trim())) {
            throw new IllegalArgumentException("fontFamily is not an allowed font");
        }
        return value.trim();
    }

    private static String coerce(String value, String fallback, java.util.function.Function<String, String> validator) {
        if (value == null) {
            return fallback;
        }
        try {
            return validator.apply(value);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static String writeJson(PlatformThemeResponse theme) {
        try {
            return MAPPER.writeValueAsString(theme);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize platform theme", ex);
        }
    }
}
