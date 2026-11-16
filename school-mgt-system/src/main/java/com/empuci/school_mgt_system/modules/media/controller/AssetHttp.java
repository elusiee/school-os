package com.empuci.school_mgt_system.modules.media.controller;

import com.empuci.school_mgt_system.modules.media.service.AssetService.AssetContent;
import org.springframework.http.*;

import java.nio.charset.StandardCharsets;

/** Shared response building for asset downloads. */
final class AssetHttp {

    private static final String CONTENT_SECURITY_POLICY = "Content-Security-Policy";

    private AssetHttp() {
    }

    /**
     * Downloads by default. Only real pictures may be shown inline, and only when asked for
     * (inline=true), so a stored file can never be rendered as a web page. ETag + 304 lets
     * clients cache a logo without re-downloading it.
     */
    static ResponseEntity<byte[]> content(AssetContent file, boolean inline, String ifNoneMatch) {
        String etag = "\"" + file.sha256() + "\"";
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }

        boolean showInline = inline && file.inlineSafe();
        ContentDisposition disposition = (showInline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(CONTENT_SECURITY_POLICY, "default-src 'none'; sandbox")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300, must-revalidate")
                .eTag(etag)
                .body(file.bytes());
    }
}
