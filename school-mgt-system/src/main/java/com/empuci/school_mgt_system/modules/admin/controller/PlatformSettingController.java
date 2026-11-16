package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.config.RecaptchaConfigService;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSettingUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSettingResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSettingManagerService;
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

    @GetMapping
    @PreAuthorize("hasAuthority('SYSTEM_VIEW')")
    public ResponseEntity<List<PlatformSettingResponse>> getAllSettings() {
        return ResponseEntity.ok(settingService.getAllSettings());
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