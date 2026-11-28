package com.empuci.school_mgt_system.common.notification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.common.notification.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/notifications/manage")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "external_notifications", displayName = "external notifications")
public class NotificationManagementController {
    private final NotificationManagementService service;
    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_SEND')")
    public ResponseEntity<NotificationResponse> send(@Valid @RequestBody NotificationManageRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.send(request));
    }
    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'NOTIFICATION_MANAGE')")
    public Page<NotificationResponse> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return service.list(PageRequest.of(page, Math.min(size, 100)));
    }
}
