package com.empuci.school_mgt_system.modules.media.archive;

import com.empuci.school_mgt_system.modules.media.service.AssetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartRequest;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.UUID;

/**
 * Keeps a copy of every spreadsheet uploaded to an import endpoint (score uploads, student bulk import)
 * in the school's media library, without touching the import code.
 *
 * It runs AFTER the endpoint has finished, and only when the endpoint answered 2xx, so:
 *  - a request that was rejected (not signed in, wrong school, no permission) is never archived;
 *  - a failed import is never archived;
 *  - nothing that goes wrong here (wrong type, infected file, quota, storage problem) can affect the import:
 *    the error is logged and swallowed.
 * The file is stored under the signed-in user's school, as category IMPORT_FILE.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImportArchiveInterceptor implements HandlerInterceptor {

    private final AssetService assetService;

    @Value("${app.assets.archive-imports:true}")
    private boolean enabled;

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        if (!enabled || ex != null || !"POST".equalsIgnoreCase(request.getMethod())) {
            return;
        }
        int status = response.getStatus();
        if (status < 200 || status >= 300) {
            return;
        }

        try {
            if (!(request instanceof MultipartRequest multipart)) {
                return;
            }
            MultipartFile file = multipart.getFile("file");
            if (file == null || file.isEmpty()) {
                return;
            }
            assetService.archiveImport(file, label(request.getRequestURI()), branchHeader(request));
        } catch (Exception e) {
            log.warn("Uploaded import sheet was not archived: {}", e.getMessage());
        }
    }

    static String label(String uri) {
        if (uri == null) return "Import";
        if (uri.endsWith("/scores/subject/upload")) return "Subject score upload";
        if (uri.endsWith("/scores/upload")) return "Score upload";
        if (uri.endsWith("/students/upload/bulk")) return "Student import";
        return "Import";
    }

    private static UUID branchHeader(HttpServletRequest request) {
        String header = request.getHeader("X-Active-Branch");
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(header.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
