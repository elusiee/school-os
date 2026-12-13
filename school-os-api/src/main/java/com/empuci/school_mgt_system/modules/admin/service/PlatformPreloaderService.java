package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPreloaderRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPreloaderResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformSetting;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformSettingRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Single source of truth for the global (platform-wide) pre-loader configuration.
 * Persisted as non-sensitive JSON in platform_settings[PLATFORM_PRELOADER].
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformPreloaderService {

    public static final String KEY_PLATFORM_PRELOADER = "PLATFORM_PRELOADER";

    public static final PlatformPreloaderResponse DEFAULT_PRELOADER = new PlatformPreloaderResponse(
            true,
            "School OS",
            "Preparing your workspace...",
            "RING",
            true,
            true,
            null
    );

    private static final Pattern HEX_COLOR =
            Pattern.compile("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");

    private static final Set<String> ALLOWED_VARIANTS = Set.of("RING", "PULSE", "MINIMAL");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PlatformSettingRepository settingRepository;

    @Cacheable(value = "platformPreloader", key = "'preloader'")
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformPreloaderResponse getPreloader() {
        return readPreloader();
    }

    @CacheEvict(value = "platformPreloader", allEntries = true)
    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformPreloaderResponse updatePreloader(PlatformPreloaderRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Platform preloader request is required");
        }

        PlatformPreloaderResponse current = readPreloader();
        PlatformPreloaderResponse updated = new PlatformPreloaderResponse(
                request.enabled() != null ? request.enabled() : current.enabled(),
                request.name() != null ? sanitizeName(request.name()) : current.name(),
                request.tagline() != null ? sanitizeTagline(request.tagline()) : current.tagline(),
                request.variant() != null ? validateVariant(request.variant()) : current.variant(),
                request.showProgressBar() != null ? request.showProgressBar() : current.showProgressBar(),
                request.transitionOnRouteChange() != null
                        ? request.transitionOnRouteChange()
                        : current.transitionOnRouteChange(),
                request.accentColor() != null
                        ? normalizeOptionalColor(request.accentColor())
                        : current.accentColor()
        );

        PlatformSetting setting = settingRepository.findById(KEY_PLATFORM_PRELOADER)
                .orElseGet(() -> PlatformSetting.builder()
                        .settingKey(KEY_PLATFORM_PRELOADER)
                        .build());
        setting.setSettingValue(writeJson(updated));
        setting.setIsSensitive(false);
        setting.setDescription("Platform pre-loader configuration (JSON, non-sensitive)");
        settingRepository.save(setting);

        return updated;
    }

    private PlatformPreloaderResponse readPreloader() {
        Optional<PlatformSetting> stored = settingRepository.findById(KEY_PLATFORM_PRELOADER);
        if (stored.isEmpty() || stored.get().getSettingValue() == null
                || stored.get().getSettingValue().isBlank()) {
            return DEFAULT_PRELOADER;
        }

        try {
            StoredPreloader raw = MAPPER.readValue(stored.get().getSettingValue(), StoredPreloader.class);
            return new PlatformPreloaderResponse(
                    raw.enabled() != null ? raw.enabled() : DEFAULT_PRELOADER.enabled(),
                    coerce(raw.name(), DEFAULT_PRELOADER.name(), PlatformPreloaderService::sanitizeName),
                    raw.tagline() != null
                            ? coerce(raw.tagline(), DEFAULT_PRELOADER.tagline(), PlatformPreloaderService::sanitizeTagline)
                            : DEFAULT_PRELOADER.tagline(),
                    coerce(raw.variant(), DEFAULT_PRELOADER.variant(), PlatformPreloaderService::validateVariant),
                    raw.showProgressBar() != null ? raw.showProgressBar() : DEFAULT_PRELOADER.showProgressBar(),
                    raw.transitionOnRouteChange() != null
                            ? raw.transitionOnRouteChange()
                            : DEFAULT_PRELOADER.transitionOnRouteChange(),
                    raw.accentColor() != null
                            ? coerceOptional(raw.accentColor(), PlatformPreloaderService::normalizeOptionalColor)
                            : null
            );
        } catch (Exception ex) {
            log.warn("Stored {} is invalid; falling back to platform preloader defaults", KEY_PLATFORM_PRELOADER, ex);
            return DEFAULT_PRELOADER;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record StoredPreloader(
            Boolean enabled,
            String name,
            String tagline,
            String variant,
            Boolean showProgressBar,
            Boolean transitionOnRouteChange,
            String accentColor
    ) {
    }

    private static String sanitizeName(String value) {
        if (value == null) {
            throw new IllegalArgumentException("name is required");
        }
        String sanitized = value.trim()
                .replaceAll("[\\p{Cntrl}]", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (sanitized.isEmpty() || sanitized.length() > 80) {
            throw new IllegalArgumentException("name must contain 1 to 80 characters");
        }
        return sanitized;
    }

    private static String sanitizeTagline(String value) {
        if (value == null) {
            return "";
        }
        String sanitized = value.trim()
                .replaceAll("[\\p{Cntrl}]", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (sanitized.length() > 140) {
            throw new IllegalArgumentException("tagline must contain at most 140 characters");
        }
        return sanitized;
    }

    private static String validateVariant(String value) {
        if (value == null) {
            throw new IllegalArgumentException("variant is required");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_VARIANTS.contains(normalized)) {
            throw new IllegalArgumentException("variant must be one of RING, PULSE or MINIMAL");
        }
        return normalized;
    }

    private static String normalizeOptionalColor(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (!HEX_COLOR.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("accentColor must be a hex color (#RGB, #RRGGBB or #RRGGBBAA)");
        }
        return trimmed;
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

    private static String coerceOptional(String value, java.util.function.Function<String, String> validator) {
        try {
            return validator.apply(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String writeJson(PlatformPreloaderResponse preloader) {
        try {
            return MAPPER.writeValueAsString(preloader);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize platform preloader", ex);
        }
    }
}
