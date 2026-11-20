package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Runs a long archive build off the request thread. State is in the tenant_exports row. */
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantExportWorker {

    private final TenantExportService exportService;

    @Async
    public void run(UUID exportId) {
        try {
            exportService.generate(exportId);
        } catch (Exception e) {
            log.error("Unhandled failure while generating tenant export {}", exportId, e);
        }
    }
}
