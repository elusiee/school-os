package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformFeatureFlagRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformFeatureFlagResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformFeatureFlagService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/features")
@RequiredArgsConstructor
public class PlatformFeatureFlagController {

    private final PlatformFeatureFlagService featureFlagService;

    @GetMapping
    @PreAuthorize("hasAuthority('FEATURE_FLAG_VIEW')")
    public ResponseEntity<List<PlatformFeatureFlagResponse>> getAllFeatures() {
        return ResponseEntity.ok(featureFlagService.getAllFeatureFlags());
    }

    @GetMapping("/{key}")
    @PreAuthorize("hasAuthority('FEATURE_FLAG_VIEW')")
    public ResponseEntity<PlatformFeatureFlagResponse> getFeatureByKey(@PathVariable String key) {
        return ResponseEntity.ok(featureFlagService.getFeatureFlagByKey(key));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('FEATURE_FLAG_MANAGE')")
    public ResponseEntity<PlatformFeatureFlagResponse> createFeature(@RequestBody @Valid PlatformFeatureFlagRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(featureFlagService.createFeatureFlag(request));
    }

    @PatchMapping("/{key}")
    @PreAuthorize("hasAuthority('FEATURE_FLAG_MANAGE')")
    public ResponseEntity<PlatformFeatureFlagResponse> patchFeature(
            @PathVariable String key,
            @RequestBody @Valid PlatformFeatureFlagRequest request) {
        return ResponseEntity.ok(featureFlagService.updateFeatureFlag(key, request));
    }

    @DeleteMapping("/{key}")
    @PreAuthorize("hasAuthority('FEATURE_FLAG_MANAGE')")
    public ResponseEntity<Void> deleteFeature(@PathVariable String key) {
        featureFlagService.deleteFeatureFlag(key);
        return ResponseEntity.noContent().build();
    }
}
