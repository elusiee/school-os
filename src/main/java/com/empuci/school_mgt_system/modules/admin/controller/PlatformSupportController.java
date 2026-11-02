package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.support.dto.request.AdminTicketReplyRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketAssignmentRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketPriorityChangeRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketStatusChangeRequest;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketDetailResponse;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketSummaryResponse;
import com.empuci.school_mgt_system.modules.support.enums.TicketCategory;
import com.empuci.school_mgt_system.modules.support.enums.TicketPriority;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketQueryRepository.Filters;
import com.empuci.school_mgt_system.modules.support.service.SupportAttachmentService;
import com.empuci.school_mgt_system.modules.support.service.SupportTicketAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Platform support desk. Lives in the admin package so WebConfig maps it to
 * /api/v1/admin/support/tickets (no school slug) and the admin JWT filter and
 * security chain protect it. Authority checks use PLATFORM_SUPPORT_* codes,
 * which school users can never hold.
 */
@RestController
@RequestMapping("/support/tickets")
@RequiredArgsConstructor
public class PlatformSupportController {

    private final SupportTicketAdminService supportService;

    @GetMapping
    @PreAuthorize("hasAuthority('PLATFORM_SUPPORT_VIEW')")
    public ResponseEntity<Page<TicketSummaryResponse>> list(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) TicketCategory category,
            @RequestParam(required = false) UUID assignedTo,
            @RequestParam(required = false, defaultValue = "false") boolean unassigned,
            @RequestParam(required = false) Instant createdFrom,
            @RequestParam(required = false) Instant createdTo,
            @RequestParam(required = false, name = "q") String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Pageable bounded = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100), pageable.getSort());
        Filters filters = new Filters(status, category, priority, createdFrom, createdTo, search,
                organizationId, branchId, assignedTo, unassigned);
        return ResponseEntity.ok(supportService.list(filters, bounded));
    }

    @GetMapping("/{ticketId}")
    @PreAuthorize("hasAuthority('PLATFORM_SUPPORT_VIEW')")
    public ResponseEntity<TicketDetailResponse> get(@PathVariable UUID ticketId) {
        return ResponseEntity.ok(supportService.get(ticketId));
    }

    @PatchMapping("/{ticketId}/assignment")
    @PreAuthorize("hasAuthority('PLATFORM_SUPPORT_ASSIGN')")
    public ResponseEntity<TicketDetailResponse> assign(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable UUID ticketId,
            @Valid @RequestBody TicketAssignmentRequest request
    ) {
        return ResponseEntity.ok(supportService.assign(admin.adminId(), ticketId, request));
    }

    @PatchMapping("/{ticketId}/status")
    @PreAuthorize("hasAuthority('PLATFORM_SUPPORT_MANAGE')")
    public ResponseEntity<TicketDetailResponse> changeStatus(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable UUID ticketId,
            @Valid @RequestBody TicketStatusChangeRequest request
    ) {
        return ResponseEntity.ok(supportService.changeStatus(admin.adminId(), ticketId, request));
    }

    @PatchMapping("/{ticketId}/priority")
    @PreAuthorize("hasAuthority('PLATFORM_SUPPORT_MANAGE')")
    public ResponseEntity<TicketDetailResponse> changePriority(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable UUID ticketId,
            @Valid @RequestBody TicketPriorityChangeRequest request
    ) {
        return ResponseEntity.ok(supportService.changePriority(admin.adminId(), ticketId, request));
    }

    /** internal=true posts a private note; the school never sees it. */
    @PostMapping("/{ticketId}/messages")
    @PreAuthorize("hasAuthority('PLATFORM_SUPPORT_REPLY')")
    public ResponseEntity<TicketDetailResponse> reply(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable UUID ticketId,
            @Valid @RequestBody AdminTicketReplyRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(supportService.reply(admin.adminId(), ticketId, request));
    }

    @GetMapping("/{ticketId}/attachments/{attachmentId}")
    @PreAuthorize("hasAuthority('PLATFORM_SUPPORT_VIEW')")
    public ResponseEntity<byte[]> download(@PathVariable UUID ticketId, @PathVariable UUID attachmentId) {
        SupportAttachmentService.Content file = supportService.downloadAttachment(ticketId, attachmentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(file.bytes());
    }
}
