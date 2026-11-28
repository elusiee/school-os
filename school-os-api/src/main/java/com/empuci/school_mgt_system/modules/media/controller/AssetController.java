package com.empuci.school_mgt_system.modules.media.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.media.dto.response.AssetResponse;
import com.empuci.school_mgt_system.modules.media.dto.response.StorageUsageResponse;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.repository.AssetQueryRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * School media library. Becomes /{schoolSlug}/api/v1/assets through the WebConfig prefix.
 * The school is ALWAYS taken from the signed-in session; there is no organizationId anywhere in this API.
 */
@RestController
@RequestMapping("/assets")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "file_management", displayName = "file management")
public class AssetController {

    private final AssetService assetService;

    /** multipart/form-data: file (required), category (default DOCUMENT), name (optional), branchId (optional). */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSET_UPLOAD')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "asset_upload", displayName = "asset upload")
    public ResponseEntity<AssetResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "category", defaultValue = "DOCUMENT") AssetCategory category,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "branchId", required = false) UUID branchId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(assetService.upload(file, category, name, branchId));
    }

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSET_VIEW')")
    public ResponseEntity<Page<AssetResponse>> list(
            @RequestParam(required = false) AssetCategory category,
            @RequestParam(required = false, name = "q") String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Pageable bounded = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100), pageable.getSort());
        return ResponseEntity.ok(assetService.list(new AssetQueryRepository.Filters(category, search), bounded));
    }

    @GetMapping("/usage")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSET_VIEW')")
    public ResponseEntity<StorageUsageResponse> usage() {
        return ResponseEntity.ok(assetService.usage());
    }

    @GetMapping("/{assetId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSET_VIEW')")
    public ResponseEntity<AssetResponse> get(@PathVariable UUID assetId) {
        return ResponseEntity.ok(assetService.get(assetId));
    }

    /** The file itself. Send the normal Authorization header. inline=true only works for pictures. */
    @GetMapping("/{assetId}/content")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSET_VIEW')")
    public ResponseEntity<byte[]> content(
            @PathVariable UUID assetId,
            @RequestParam(value = "inline", defaultValue = "false") boolean inline,
            @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch
    ) {
        return AssetHttp.content(assetService.content(assetId), inline, ifNoneMatch);
    }

    @DeleteMapping("/{assetId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSET_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID assetId) {
        assetService.delete(assetId);
        return ResponseEntity.noContent().build();
    }
}
