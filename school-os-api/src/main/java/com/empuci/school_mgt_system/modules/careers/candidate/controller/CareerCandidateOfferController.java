package com.empuci.school_mgt_system.modules.careers.candidate.controller;

import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidatePrincipal;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferResponse;
import com.empuci.school_mgt_system.modules.careers.offer.service.CareerOfferService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/careers/me/offers")
@RequiredArgsConstructor
public class CareerCandidateOfferController {

    private final CareerOfferService offerService;

    @GetMapping
    public ResponseEntity<List<CareerOfferResponse>> list(@AuthenticationPrincipal CareerCandidatePrincipal principal) {
        return ResponseEntity.ok(offerService.listMyOffers(principal.candidateId()));
    }

    @PostMapping("/{offerId}/accept")
    public ResponseEntity<CareerOfferResponse> accept(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                      @PathVariable UUID offerId) {
        return ResponseEntity.ok(offerService.acceptMyOffer(principal.candidateId(), offerId));
    }

    @PostMapping("/{offerId}/decline")
    public ResponseEntity<CareerOfferResponse> decline(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                       @PathVariable UUID offerId) {
        return ResponseEntity.ok(offerService.declineMyOffer(principal.candidateId(), offerId));
    }
}
