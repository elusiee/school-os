package com.empuci.school_mgt_system.modules.careers.candidate.controller;

import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateDocumentResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateDocument;
import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidatePrincipal;
import com.empuci.school_mgt_system.modules.careers.candidate.service.CareerCandidateDocumentService;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/careers/me/documents")
@RequiredArgsConstructor
public class CareerCandidateDocumentController {

    private final CareerCandidateDocumentService service;
    private final AssetStorage assetStorage;

    @GetMapping
    public ResponseEntity<List<CareerCandidateDocumentResponse>> list(@AuthenticationPrincipal CareerCandidatePrincipal principal) {
        return ResponseEntity.ok(service.list(principal.candidateId()));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CareerCandidateDocumentResponse> upload(
            @AuthenticationPrincipal CareerCandidatePrincipal principal,
            @RequestParam(name = "documentType", required = false) String documentType,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.upload(principal.candidateId(), documentType, file));
    }

    @GetMapping("/{documentId}/download")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal CareerCandidatePrincipal principal, @PathVariable UUID documentId) {
        CareerCandidateDocument doc = service.getOwnedForDownload(principal.candidateId(), documentId);
        byte[] bytes = assetStorage.read(doc.getStorageKey());
        ContentDisposition disposition = ContentDisposition.attachment().filename(doc.getOriginalFileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(doc.getContentType()))
                .contentLength(bytes.length)
                .body(bytes);
    }
}
