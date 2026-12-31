package com.empuci.school_mgt_system.modules.hostel.controller;

import com.empuci.school_mgt_system.modules.hostel.service.ParentHostelService;
import com.empuci.school_mgt_system.modules.hostel.service.ParentHostelService.CreateParentLeaveRequest;
import com.empuci.school_mgt_system.modules.hostel.service.ParentHostelService.ParentHostelSummary;
import com.empuci.school_mgt_system.modules.hostel.service.ParentHostelService.ParentLeaveRequestView;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Linked-child parent hostel endpoints (Phase G).
 * Exempted from branch-header enforcement in BranchInterceptor (/parents/me/hostel).
 * Linked-child ownership is verified on every call inside ParentHostelService.
 * Excludes welfare/safeguarding records, dietary details, roommates, and Gate departure (D8).
 */
@RestController
@RequestMapping("/parents/me/hostel")
@RequiredArgsConstructor
public class ParentHostelController {

    private final ParentHostelService parentHostelService;

    @GetMapping("/children/{studentId}/summary")
    public ResponseEntity<ParentHostelSummary> getChildSummary(@PathVariable UUID studentId) {
        return ResponseEntity.ok(parentHostelService.getChildHostelSummary(requireOrg(), studentId));
    }

    @PostMapping("/children/{studentId}/leave-requests")
    public ResponseEntity<ParentLeaveRequestView> submitLeaveRequest(
            @PathVariable UUID studentId, @Valid @RequestBody CreateParentLeaveRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(parentHostelService.submitLeaveRequest(requireOrg(), studentId, req));
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organisation context is required");
        }
        return orgId;
    }
}
