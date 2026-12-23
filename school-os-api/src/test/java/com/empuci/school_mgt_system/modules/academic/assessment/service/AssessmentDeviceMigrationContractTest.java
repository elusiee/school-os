package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentDeviceMigrationContractTest {

    private String migration() throws IOException {
        try (var input = new ClassPathResource(
                "db/migration/V104__assessment_device_identity_and_operations.sql").getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void persistsOnlyHashedCredentialsAndEnforcesVenueDeviceLeaseUniqueness() throws IOException {
        String sql = migration();

        assertThat(sql).contains(
                "enrollment_code_hash VARCHAR(64)",
                "device_token_hash VARCHAR(64) UNIQUE",
                "access_code_hash VARCHAR(64)",
                "candidate_token_hash VARCHAR(64)",
                "CREATE UNIQUE INDEX uq_assessment_active_lease_per_computer",
                "CREATE UNIQUE INDEX uq_assessment_active_lease_per_candidate",
                "CREATE TRIGGER trg_assessment_device_events_immutable");
        assertThat(sql).doesNotContain("device_token TEXT", "candidate_token TEXT", "access_code TEXT");
    }

    @Test
    void requiresManualCheckInReasonsAndValidReleasedLeaseMetadata() throws IOException {
        String sql = migration();

        assertThat(sql).contains(
                "manual_reason IS NOT NULL",
                "length(trim(manual_reason)) BETWEEN 1 AND 500",
                "release_reason IS NOT NULL",
                "length(trim(release_reason)) BETWEEN 1 AND 500",
                "status <> 'SUBMITTED_PENDING_RELEASE'",
                "release_confirmed_at IS NOT NULL");
    }

    @Test
    void secureCleanupMigrationAddsOnlyHashedNonceAndCompletionMetadata() throws IOException {
        try (var input = new ClassPathResource(
                "db/migration/V110__secure_assessment_device_cleanup_release.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "cleanup_nonce_hash VARCHAR(64)",
                    "cleanup_nonce_expires_at TIMESTAMPTZ",
                    "cleanup_required_at TIMESTAMPTZ",
                    "cleanup_completed_at TIMESTAMPTZ",
                    "chk_assessment_device_cleanup_nonce",
                    "chk_assessment_device_cleanup_completion");
            assertThat(sql).doesNotContain("cleanup_nonce TEXT", "cleanup_nonce_plain");
        }
    }
}
