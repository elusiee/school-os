package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformUserPatchRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUserDetailResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformUserManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class PlatformUserManagerController {

    private final PlatformUserManagerService userManagerService;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public ResponseEntity<List<PlatformUserDetailResponse>> getAllUsers() {
        return ResponseEntity.ok(userManagerService.getAllUsers());
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public ResponseEntity<PlatformUserDetailResponse> getUserById(@PathVariable UUID userId) {
        return ResponseEntity.ok(userManagerService.getUserById(userId));
    }

    @PatchMapping("/{userId}")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> patchUser(@PathVariable UUID userId, @RequestBody @Valid PlatformUserPatchRequest request) {
        userManagerService.updateUserProfile(userId, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/activate")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> activateUser(@PathVariable UUID userId) {
        userManagerService.updateUserActivationState(userId, true);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/suspend")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> suspendUser(@PathVariable UUID userId) {
        userManagerService.updateUserActivationState(userId, false);
        return ResponseEntity.noContent().build();
    }
}
