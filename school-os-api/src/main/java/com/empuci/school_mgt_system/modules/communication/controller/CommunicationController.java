package com.empuci.school_mgt_system.modules.communication.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.communication.dto.*;
import com.empuci.school_mgt_system.modules.communication.service.CommunicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

@RestController
@RequestMapping("/communication")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "news", displayName = "news")
public class CommunicationController {
    private final CommunicationService service;
    @GetMapping("/announcements")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_VIEW')")
    public Page<AnnouncementResponse> announcements(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        validPage(page, size);
        return service.list(PageRequest.of(page, Math.min(size, 100)));
    }
    @GetMapping("/announcements/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_VIEW')")
    public AnnouncementResponse get(@PathVariable UUID id) { return service.get(id); }
    @PostMapping("/announcements")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_CREATE')")
    public ResponseEntity<AnnouncementResponse> create(@Valid @RequestBody AnnouncementRequest request) { return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request)); }
    @PutMapping("/announcements/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_UPDATE')")
    public AnnouncementResponse update(@PathVariable UUID id, @Valid @RequestBody AnnouncementRequest request) { return service.update(id, request); }
    @PostMapping("/announcements/{id}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_PUBLISH')")
    public AnnouncementResponse publish(@PathVariable UUID id) { return service.publish(id); }
    @PostMapping("/announcements/{id}/archive")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ANNOUNCEMENT_DELETE')")
    public AnnouncementResponse archive(@PathVariable UUID id) { return service.archive(id); }
    @PostMapping("/messages")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'MESSAGE_SEND')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "internal_messages", displayName = "internal messages")
    public ResponseEntity<MessageResponse> send(@Valid @RequestBody MessageRequest request) { return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.send(request)); }
    @GetMapping("/messages")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'MESSAGE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "internal_messages", displayName = "internal messages")
    public Page<MessageResponse> messages(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        validPage(page, size);
        return service.listMessages(PageRequest.of(page, Math.min(size, 100)));
    }

    private static void validPage(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be >= 0 and size must be >= 1");
        }
    }
}
