package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.BootstrapDiagnostics;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.command", havingValue = "bootstrap-platform-admin")
public class PlatformAdminBootstrapRunner implements ApplicationRunner {

    private final PlatformAdminBootstrapService bootstrapService;

    @Override
    public void run(ApplicationArguments args) {
        long started = System.nanoTime();
        try {
            BootstrapDiagnostics.stage("RUNNER_STARTED");
            BootstrapDiagnostics.logJvmMemory();
            bootstrapService.provisionInitialSuperAdmin();
            BootstrapDiagnostics.stage("COMPLETED");
            BootstrapDiagnostics.completed(elapsedMs(started));
        } catch (Exception failure) {
            // Service stages set the current stage; preserve and rethrow the
            // original exception after recording diagnostics.
            BootstrapDiagnostics.failure(BootstrapDiagnostics.currentStage(), failure);
            throw failure;
        } finally {
            BootstrapDiagnostics.clearStage();
        }
    }

    private static long elapsedMs(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000L;
    }
}
