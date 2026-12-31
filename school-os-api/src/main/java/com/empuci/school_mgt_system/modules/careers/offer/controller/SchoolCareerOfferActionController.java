package com.empuci.school_mgt_system.modules.careers.offer.controller;

import com.empuci.school_mgt_system.modules.careers.offer.dto.*;
import com.empuci.school_mgt_system.modules.careers.offer.service.CareerOfferService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/careers/recruitment/offers")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.RECRUITMENT, displayName = "recruitment and careers")
public class SchoolCareerOfferActionController {

    private final CareerOfferService offerService;

    @PutMapping("/{offerId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_OFFER_MANAGE')")
    public ResponseEntity<CareerOfferResponse> updateDraft(@PathVariable UUID offerId,
                                                           @Valid @RequestBody CareerOfferUpdateDraftRequest request) {
        return ResponseEntity.ok(offerService.updateDraft(offerId, request));
    }

    @PostMapping("/{offerId}/send")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_OFFER_MANAGE')")
    public ResponseEntity<CareerOfferResponse> send(@PathVariable UUID offerId) {
        return ResponseEntity.ok(offerService.sendOffer(offerId));
    }

    @PostMapping("/{offerId}/revoke")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_OFFER_MANAGE')")
    public ResponseEntity<CareerOfferResponse> revoke(@PathVariable UUID offerId,
                                                      @RequestBody(required = false) CareerOfferRevokeRequest request) {
        return ResponseEntity.ok(offerService.revokeOffer(offerId, request));
    }

    @GetMapping("/{offerId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_OFFER_VIEW')")
    public ResponseEntity<List<CareerOfferHistoryResponse>> history(@PathVariable UUID offerId) {
        return ResponseEntity.ok(offerService.listHistory(offerId));
    }
}
