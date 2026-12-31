package com.empuci.school_mgt_system.modules.careers.offer.controller;

import com.empuci.school_mgt_system.modules.careers.offer.dto.*;
import com.empuci.school_mgt_system.modules.careers.offer.service.CareerOfferService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/careers/recruitment/applications/{applicationId}/offers")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.RECRUITMENT, displayName = "recruitment and careers")
public class SchoolCareerOfferController {

    private final CareerOfferService offerService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_OFFER_VIEW')")
    public ResponseEntity<List<CareerOfferResponse>> list(@PathVariable UUID applicationId) {
        return ResponseEntity.ok(offerService.listByApplication(applicationId));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_OFFER_MANAGE')")
    public ResponseEntity<CareerOfferResponse> create(@PathVariable UUID applicationId,
                                                      @Valid @RequestBody CareerOfferCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(offerService.createDraft(applicationId, request));
    }
}
