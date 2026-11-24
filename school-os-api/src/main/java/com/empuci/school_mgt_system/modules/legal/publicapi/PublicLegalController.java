package com.empuci.school_mgt_system.modules.legal.publicapi;

import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.*;
import com.empuci.school_mgt_system.modules.legal.service.DataSubjectRequestService;
import com.empuci.school_mgt_system.modules.legal.service.LegalDocumentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;

/**
 * Public, signed-out legal pages: /api/v1/public/legal/...
 * The package "modules.legal.publicapi" is excluded from the school-slug prefix (WebConfig edit made by the
 * installer) and /api/v1/public/** skips the tenant and branch interceptors and is permitted in SecurityConfig.
 * Rate limiting and the global exception handling still apply.
 */
@RestController
@RequestMapping("/api/${app.api.version:v1}/public/legal")
@RequiredArgsConstructor
public class PublicLegalController {

    private final LegalDocumentService documentService;
    private final DataSubjectRequestService requestService;

    /** The live documents (key, title, version, effective date). Link your website footer to these. */
    @GetMapping("/documents")
    public ResponseEntity<List<PublicDocumentSummary>> documents() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(documentService.listPublished());
    }

    /** The live text (markdown) of one document; ?version=1.0 returns an earlier published version. */
    @GetMapping("/documents/{key}")
    public ResponseEntity<PublicDocument> document(
            @PathVariable String key,
            @RequestParam(value = "version", required = false) String version
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(documentService.getPublished(key, version));
    }

    /** The "request my data / delete my data" form of the Privacy Policy (no sign-in). */
    @PostMapping("/data-requests")
    public ResponseEntity<RequestReceivedResponse> submitDataRequest(@Valid @RequestBody CreatePublicRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(requestService.createPublic(request));
    }
}
