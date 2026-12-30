package com.empuci.school_mgt_system.modules.gate.controller;

import com.empuci.school_mgt_system.modules.gate.dto.request.PickupAuthorizeRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupCancelRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ParentDismissalUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ParentPickupPreferenceRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentGateAuthorizationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentDismissalStateResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentPickupCredentialResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentPickupPreferencesResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentGateSummaryResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.ParentGateTimelineItem;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupAuthorizationResponse;
import com.empuci.school_mgt_system.modules.gate.service.GatePickupService;
import com.empuci.school_mgt_system.modules.gate.service.ParentGateService;
import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalService;
import com.empuci.school_mgt_system.modules.gate.service.GatePolicyManagementService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/parents/me/gate")
@RequiredArgsConstructor
@RequiresEntitlement(code = "parent_portal", displayName = "parent portal")
public class ParentGateController {

    private final ParentGateService parentGateService;
    private final GatePickupService gatePickupService;
    private final StudentDismissalService studentDismissalService;
    private final GatePolicyManagementService gatePolicyManagementService;

    @GetMapping("/children/{studentId}/summary")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<ParentGateSummaryResponse> summary(@PathVariable UUID studentId) {
        return ResponseEntity.ok(parentGateService.summary(studentId, currentParentUserId()));
    }

    @GetMapping("/children/{studentId}/timeline")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<List<ParentGateTimelineItem>> timeline(
            @PathVariable UUID studentId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return ResponseEntity.ok(parentGateService.timeline(studentId, currentParentUserId(), from, to));
    }

    @GetMapping("/children/{studentId}/dismissal-authorization")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<ParentDismissalStateResponse> dismissalAuthorization(@PathVariable UUID studentId) {
        return ResponseEntity.ok(studentDismissalService.parentState(studentId, currentParentUserId()));
    }

    @PutMapping("/children/{studentId}/dismissal-authorization")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<ParentDismissalStateResponse> updateDismissalAuthorization(
            @PathVariable UUID studentId,
            @Valid @RequestBody ParentDismissalUpdateRequest request) {
        return ResponseEntity.ok(studentDismissalService.updateParentDecision(
                studentId, request, currentParentUserId()));
    }

    @PutMapping("/pickup-preferences")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<UUID> updatePickupPreferences(
            @Valid @RequestBody ParentPickupPreferenceRequest request) {
        return ResponseEntity.ok(gatePolicyManagementService.updateParentPreferences(
                currentParentUserId(), request).getId());
    }

    @GetMapping("/pickup-preferences")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<ParentPickupPreferencesResponse> pickupPreferences() {
        return ResponseEntity.ok(
                gatePolicyManagementService.getParentPickupPreferences(currentParentUserId()));
    }

    @GetMapping("/children/{studentId}/authorizations")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<List<ParentGateAuthorizationResponse>> authorizations(
            @PathVariable UUID studentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(parentGateService.authorizations(studentId, currentParentUserId(), page, size));
    }

    @GetMapping("/children/{studentId}/authorizations/{authorizationId}/credential")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<ParentPickupCredentialResponse> credential(
            @PathVariable UUID studentId, @PathVariable UUID authorizationId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(parentGateService.credential(studentId, authorizationId, currentParentUserId()));
    }

    @GetMapping(value = "/children/{studentId}/photo", produces = {"image/png", "image/jpeg", "image/webp"})
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<byte[]> photo(@PathVariable UUID studentId) {
        var photo = parentGateService.photo(studentId, currentParentUserId());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.bytes());
    }

    @PostMapping("/children/{studentId}/authorizations")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<PickupAuthorizationResponse> authorize(
            @PathVariable UUID studentId, @Valid @RequestBody PickupAuthorizeRequest request) {
        if (!studentId.equals(request.studentProfileId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student does not match the authorization request");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gatePickupService.authorize(request, currentParentUserId()));
    }

    @PostMapping("/authorizations/{authorizationId}/cancel")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<Void> cancel(
            @PathVariable UUID authorizationId,
            @Valid @RequestBody(required = false) PickupCancelRequest request) {
        gatePickupService.cancelAuthorization(authorizationId, request, currentParentUserId());
        return ResponseEntity.noContent().build();
    }

    private UUID currentParentUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof AuthenticatedUser user) {
            return user.userId();
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated parent is required");
    }
}
