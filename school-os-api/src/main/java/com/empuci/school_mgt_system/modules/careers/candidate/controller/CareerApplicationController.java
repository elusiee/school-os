package com.empuci.school_mgt_system.modules.careers.candidate.controller;

import com.empuci.school_mgt_system.modules.careers.application.dto.*;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationDocument;
import com.empuci.school_mgt_system.modules.careers.application.service.CareerApplicationService;
import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidatePrincipal;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/careers/me/applications")
@RequiredArgsConstructor
public class CareerApplicationController {

    private final CareerApplicationService service;
    private final AssetStorage assetStorage;

    @PostMapping
    public ResponseEntity<CareerApplicationResponse> submit(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                             @Valid @RequestBody CareerApplicationSubmitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.submit(principal.candidateId(), request));
    }

    @GetMapping
    public ResponseEntity<CareerApplicationPageResponse<CareerApplicationResponse>> mine(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                                                          @RequestParam(defaultValue = "0") int page,
                                                                                          @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listMine(principal.candidateId(), page, size));
    }

    @GetMapping("/{applicationId}")
    public ResponseEntity<CareerApplicationResponse> getMine(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                             @PathVariable UUID applicationId) {
        return ResponseEntity.ok(service.getMine(principal.candidateId(), applicationId));
    }

    @PostMapping("/{applicationId}/withdraw")
    public ResponseEntity<CareerApplicationResponse> withdraw(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                              @PathVariable UUID applicationId) {
        return ResponseEntity.ok(service.withdraw(principal.candidateId(), applicationId));
    }

    @GetMapping("/{applicationId}/documents")
    public ResponseEntity<List<CareerApplicationDocumentResponse>> documents(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                                              @PathVariable UUID applicationId) {
        return ResponseEntity.ok(service.listMyDocuments(principal.candidateId(), applicationId));
    }

    @PostMapping(value = "/{applicationId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CareerApplicationDocumentResponse> upload(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                                                    @PathVariable UUID applicationId,
                                                                    @RequestParam(name = "documentType", required = false) String documentType,
                                                                    @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.uploadDocument(principal.candidateId(), applicationId, documentType, file));
    }

    @GetMapping("/{applicationId}/documents/{documentId}/download")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal CareerCandidatePrincipal principal,
                                           @PathVariable UUID applicationId,
                                           @PathVariable UUID documentId) {
        CareerApplicationDocument doc = service.getOwnedDocumentForDownload(principal.candidateId(), applicationId, documentId);
        byte[] bytes = assetStorage.read(doc.getStorageKey());
        ContentDisposition disposition = ContentDisposition.attachment().filename(doc.getOriginalFileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(doc.getContentType()))
                .contentLength(bytes.length)
                .body(bytes);
    }
}


