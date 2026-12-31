package com.empuci.school_mgt_system.modules.transport.controller;

import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.CreateAllocationRequest;
import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.ParentAllocationView;
import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.ParentRouteOption;
import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.ParentStopOption;
import com.empuci.school_mgt_system.modules.transport.service.TransportAllocationService;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Linked-child parent transport endpoints (Phase F — T2 read & request ONLY).
 * Exempted from branch-header enforcement in BranchInterceptor (/parents/me/transport);
 * linked-child ownership is verified on every call inside TransportAllocationService.
 * Parents can NEVER approve, reject, cancel, or mutate approved allocations directly.
 */
@RestController
@RequestMapping("/parents/me/transport")
@RequiredArgsConstructor
public class ParentTransportController {

    private final TransportAllocationService allocationService;

    @GetMapping("/children/{studentId}/allocations")
    public ResponseEntity<List<ParentAllocationView>> listChildAllocations(@PathVariable UUID studentId) {
        return ResponseEntity.ok(allocationService.listParentChildAllocations(requireOrg(), studentId));
    }

    @GetMapping("/children/{studentId}/routes")
    public ResponseEntity<List<ParentRouteOption>> listChildRoutes(@PathVariable UUID studentId) {
        return ResponseEntity.ok(allocationService.listParentChildRoutes(requireOrg(), studentId));
    }

    @GetMapping("/children/{studentId}/routes/{routeId}/stops")
    public ResponseEntity<List<ParentStopOption>> listChildRouteStops(
            @PathVariable UUID studentId, @PathVariable UUID routeId) {
        return ResponseEntity.ok(allocationService.listParentChildRouteStops(requireOrg(), studentId, routeId));
    }

    @PostMapping("/children/{studentId}/requests")
    public ResponseEntity<List<ParentAllocationView>> submitAllocationRequest(
            @PathVariable UUID studentId, @Valid @RequestBody CreateAllocationRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(allocationService.createParentAllocationRequest(requireOrg(), studentId, req));
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organisation context is required");
        }
        return orgId;
    }
}
