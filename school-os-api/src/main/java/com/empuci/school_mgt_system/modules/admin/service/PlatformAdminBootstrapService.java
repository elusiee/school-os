package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.BootstrapDiagnostics;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformRole;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * One-time provisioning for the first platform administrator.
 *
 * <p>This deliberately refuses to create a second administrator if the platform
 * already has any administrator account. It never changes an existing password.
 * Diagnostics never log credential values or the configured email address.</p>
 */
@Service
@RequiredArgsConstructor
public class PlatformAdminBootstrapService {

    private final PlatformAdminRepository adminRepository;
    private final PlatformRoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${PLATFORM_ADMIN_EMAIL:}")
    private String configuredEmail;

    @Value("${PLATFORM_ADMIN_PASSWORD:}")
    private String configuredPassword;

    @Value("${PLATFORM_ADMIN_FIRST_NAME:}")
    private String configuredFirstName;

    @Value("${PLATFORM_ADMIN_LAST_NAME:}")
    private String configuredLastName;

    @Transactional(transactionManager = "adminTransactionManager")
    public void provisionInitialSuperAdmin() {
        BootstrapDiagnostics.stage("CONFIG_VALIDATION");
        String email = configuredEmail == null
                ? ""
                : configuredEmail.trim().toLowerCase(Locale.ROOT);

        if (email.isBlank()) {
            throw new IllegalStateException("PLATFORM_ADMIN_EMAIL is required for bootstrap.");
        }
        if (configuredPassword == null || configuredPassword.length() < 16) {
            throw new IllegalStateException("PLATFORM_ADMIN_PASSWORD must contain at least 16 characters.");
        }
        if (configuredPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("PLATFORM_ADMIN_PASSWORD must not exceed 72 UTF-8 bytes (BCrypt limit).");
        }
        BootstrapDiagnostics.configurationValidated();

        // Both datasource pools are initialized before ApplicationRunner runs;
        // no URLs, usernames or credentials are logged here.
        BootstrapDiagnostics.stage("DATABASE_CONNECTIONS");
        BootstrapDiagnostics.databaseConnectionsEstablished();

        BootstrapDiagnostics.stage("ADMIN_EXISTENCE_CHECK");
        boolean existsForConfiguredEmail = adminRepository.existsByEmail(email);
        long administratorCount = adminRepository.count();
        BootstrapDiagnostics.administratorCheckCompleted(existsForConfiguredEmail, administratorCount);

        if (existsForConfiguredEmail) {
            BootstrapDiagnostics.provisioningSkippedAlreadyExists();
            return;
        }

        if (administratorCount > 0) {
            throw new IllegalStateException(
                    "Platform administrators already exist, but not for the configured email. "
                            + "Refusing to create another bootstrap super administrator."
            );
        }

        BootstrapDiagnostics.stage("ADMIN_PROVISIONING");
        BootstrapDiagnostics.provisioningStarted();

        PlatformRole superAdminRole = roleRepository.findByCode("SUPER_ADMIN")
                .orElseThrow(() -> new IllegalStateException(
                        "SUPER_ADMIN role is missing. Run the admin Flyway migrations before bootstrap."
                ));

        PlatformAdmin admin = PlatformAdmin.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(configuredPassword))
                .firstName(configuredFirstName == null || configuredFirstName.isBlank()
                        ? "Platform" : configuredFirstName.trim())
                .lastName(configuredLastName == null || configuredLastName.isBlank()
                        ? "Administrator" : configuredLastName.trim())
                .status("ACTIVE")
                .build();

        admin.getRoles().add(superAdminRole);
        adminRepository.saveAndFlush(admin);

        BootstrapDiagnostics.provisioningCompleted();
    }
}
