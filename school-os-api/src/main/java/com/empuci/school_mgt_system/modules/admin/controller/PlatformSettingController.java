package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.config.RecaptchaConfigService;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPreloaderRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSettingUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformThemeRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPreloaderResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSettingResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPreloaderService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSettingManagerService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.admin.service.RecaptchaAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/settings")
@RequiredArgsConstructor
public class PlatformSettingController {

    private final PlatformSettingManagerService settingService;
    private final RecaptchaAdminService service;
    private final RecaptchaConfigService configService;
    private final PlatformThemeService platformThemeService;
    private final PlatformPreloaderService platformPreloaderService;

    @GetMapping
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<List<PlatformSettingResponse>> getAllSettings() {
        return ResponseEntity.ok(settingService.getAllSettings());
    }

    /** Literal route: Spring MVC prefers this over the generic /settings/{key} mapping. */
    @GetMapping("/theme")
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<PlatformThemeResponse> getTheme() {
        return ResponseEntity.ok(platformThemeService.getTheme());
    }

    @PutMapping("/theme")
    @PreAuthorize("hasAuthority('SYSTEM_MANAGE')")
    public ResponseEntity<PlatformThemeResponse> updateTheme(
            @RequestBody @Valid PlatformThemeRequest request) {
        return ResponseEntity.ok(platformThemeService.updateTheme(request));
    }

    @GetMapping("/preloader")
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<PlatformPreloaderResponse> getPreloader() {
        return ResponseEntity.ok(platformPreloaderService.getPreloader());
    }

    @PutMapping("/preloader")
    @PreAuthorize("hasAuthority('SYSTEM_MANAGE')")
    public ResponseEntity<PlatformPreloaderResponse> updatePreloader(
            @RequestBody @Valid PlatformPreloaderRequest request) {
        return ResponseEntity.ok(platformPreloaderService.updatePreloader(request));
    }

    @GetMapping("/{key}")
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<PlatformSettingResponse> getSettingByKey(@PathVariable String key) {
        return ResponseEntity.ok(settingService.getSettingByKey(key));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('SYSTEM_MANAGE')")
    public ResponseEntity<PlatformSettingResponse> saveOrUpdateSetting(
            @RequestBody @Valid PlatformSettingUpsertRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(settingService.upsertSetting(request, principal.adminId()));
    }

    @PutMapping("/recaptcha")
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<Void> update(
            @RequestBody @Valid PlatformSettingManagerService.RecaptchaUpdateRequest req,
            @AuthenticationPrincipal PlatformAdmin admin) {
        settingService.updateRecaptchaConfig(req, admin.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/recaptcha")
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public Map<String, Object> read() {
        var cfg = settingService.loadRecaptchaConfig();
        String secret = cfg.secretKey();
        String masked = secret == null || secret.length() < 4
                ? "****"
                : "****" + secret.substring(secret.length() - 4);

        return Map.of(
                "siteKey",          cfg.siteKey() == null ? "" : cfg.siteKey(),
                "secretKeyMasked",  masked,
                "minScore",         cfg.minScore()
        );
    }
}