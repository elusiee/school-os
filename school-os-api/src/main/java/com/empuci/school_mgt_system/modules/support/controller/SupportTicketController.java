package com.empuci.school_mgt_system.modules.support.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.support.dto.request.CreateTicketRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketReopenRequest;
import com.empuci.school_mgt_system.modules.support.dto.request.TicketReplyRequest;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketAttachmentResponse;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketDetailResponse;
import com.empuci.school_mgt_system.modules.support.dto.response.TicketSummaryResponse;
import com.empuci.school_mgt_system.modules.support.enums.TicketCategory;
import com.empuci.school_mgt_system.modules.support.enums.TicketPriority;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketQueryRepository.Filters;
import com.empuci.school_mgt_system.modules.support.service.SupportAttachmentService;
import com.empuci.school_mgt_system.modules.support.service.SupportTicketService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * School-facing support tickets. The class mapping becomes
 * /{schoolSlug}/api/v1/support/tickets through the project's WebConfig prefix.
 */
@RestController
@RequestMapping("/support/tickets")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "support", displayName = "support")
public class SupportTicketController {

    private static final String CAN_VIEW =
            "@authorizationEvaluator.hasPermission(authentication, 'SUPPORT_TICKET_VIEW_OWN') "
                    + "or @authorizationEvaluator.hasPermission(authentication, 'SUPPORT_TICKET_VIEW')";

    private final SupportTicketService ticketService;

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUPPORT_TICKET_CREATE')")
    public ResponseEntity<TicketDetailResponse> create(@Valid @RequestBody CreateTicketRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.create(request));
    }

    @GetMapping
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<Page<TicketSummaryResponse>> list(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketCategory category,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) Instant createdFrom,
            @RequestParam(required = false) Instant createdTo,
            @RequestParam(required = false, name = "q") String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Pageable bounded = org.springframework.data.domain.PageRequest.of(
                pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100), pageable.getSort());
        Filters filters = new Filters(status, category, priority, createdFrom, createdTo, search,
                null, null, null, false);
        return ResponseEntity.ok(ticketService.list(filters, bounded));
    }

    @GetMapping("/{ticketId}")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<TicketDetailResponse> get(@PathVariable UUID ticketId) {
        return ResponseEntity.ok(ticketService.get(ticketId));
    }

    @PostMapping("/{ticketId}/messages")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUPPORT_TICKET_REPLY')")
    public ResponseEntity<TicketDetailResponse> reply(
            @PathVariable UUID ticketId,
            @Valid @RequestBody TicketReplyRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.reply(ticketId, request));
    }

    @PostMapping("/{ticketId}/reopen")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUPPORT_TICKET_REOPEN')")
    public ResponseEntity<TicketDetailResponse> reopen(
            @PathVariable UUID ticketId,
            @Valid @RequestBody TicketReopenRequest request
    ) {
        return ResponseEntity.ok(ticketService.reopen(ticketId, request));
    }

    @PostMapping(value = "/{ticketId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUPPORT_TICKET_REPLY') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'SUPPORT_TICKET_CREATE')")
    public ResponseEntity<TicketAttachmentResponse> upload(
            @PathVariable UUID ticketId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "messageId", required = false) UUID messageId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ticketService.uploadAttachment(ticketId, file, messageId));
    }

    @GetMapping("/{ticketId}/attachments/{attachmentId}")
    @PreAuthorize(CAN_VIEW)
    public ResponseEntity<byte[]> download(@PathVariable UUID ticketId, @PathVariable UUID attachmentId) {
        return fileResponse(ticketService.downloadAttachment(ticketId, attachmentId));
    }

    /** Always a download, never rendered inline, and never sniffed into another type. */
    static ResponseEntity<byte[]> fileResponse(SupportAttachmentService.Content file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(file.bytes());
    }
}
