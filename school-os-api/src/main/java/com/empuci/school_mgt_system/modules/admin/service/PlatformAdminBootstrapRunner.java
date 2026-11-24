package com.empuci.school_mgt_system.modules.admin.service;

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
        bootstrapService.provisionInitialSuperAdmin();
    }
}
