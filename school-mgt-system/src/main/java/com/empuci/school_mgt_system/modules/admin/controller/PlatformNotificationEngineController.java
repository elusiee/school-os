package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformBroadcastRequest;
import com.empuci.school_mgt_system.modules.admin.service.PlatformNotificationEngineService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/broadcasts")
@RequiredArgsConstructor
public class PlatformNotificationEngineController {

    private final PlatformNotificationEngineService broadcastEngineService;

    /**
     * Programmatically executes a dynamic, multi-channel platform transmission broadscale alert.
     */
    @PostMapping
    @PreAuthorize("hasAuthority('NOTIFICATION_MANAGE')")
    public ResponseEntity<String> executePlatformBroadcast(@RequestBody @Valid PlatformBroadcastRequest request) {
        broadcastEngineService.processBroadcast(request);
        return ResponseEntity.ok("Platform system broadcast transmission packet streams processed and issued successfully.");
    }
}