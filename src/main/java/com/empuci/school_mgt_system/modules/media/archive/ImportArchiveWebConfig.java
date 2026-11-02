package com.empuci.school_mgt_system.modules.media.archive;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers the import-sheet archive on the three import endpoints:
 *   /{school}/api/v1/grading/scores/upload
 *   /{school}/api/v1/grading/scores/subject/upload
 *   /{school}/api/v1/students/upload/bulk
 * Add another path here to archive another import endpoint.
 */
@Configuration
@RequiredArgsConstructor
public class ImportArchiveWebConfig implements WebMvcConfigurer {

    private final ImportArchiveInterceptor importArchiveInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(importArchiveInterceptor)
                .addPathPatterns(
                        "/*/api/*/grading/scores/upload",
                        "/*/api/*/grading/scores/subject/upload",
                        "/*/api/*/students/upload/bulk");
    }
}
