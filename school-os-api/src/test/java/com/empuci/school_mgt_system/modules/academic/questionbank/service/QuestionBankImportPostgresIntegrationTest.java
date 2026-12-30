package com.empuci.school_mgt_system.modules.academic.questionbank.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(
        named = "SCHOOL_OS_QUESTION_BANK_IT_DB_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:5432/(?:school_os_assessment_it_[0-9]{8}|school_os_curriculum_validation_20261223)")
class QuestionBankImportPostgresIntegrationTest {

    private static final String TEST_ROLE = "school_os_flyway_test";
    private static final String ALLOWED_DATABASES =
            "jdbc:postgresql://127\\.0\\.0\\.1:5432/(?:school_os_assessment_it_[0-9]{8}|school_os_curriculum_validation_20261223)";
    private static final String CLEANUP_SQL = """
            DELETE FROM question_bank_import_batches
            WHERE organization_id = ? AND status = 'PREVIEWED' AND expires_at <= ?
            """;

    @Test
    void deletesOnlyExpiredPreviewBatchesAndCanPersistThePreviewAfterCleanup() throws SQLException {
        String url = requiredEnvironmentVariable("SCHOOL_OS_QUESTION_BANK_IT_DB_URL");
        String username = requiredEnvironmentVariable("SCHOOL_OS_QUESTION_BANK_IT_DB_USERNAME");
        String password = requiredEnvironmentVariable("SCHOOL_OS_QUESTION_BANK_IT_DB_PASSWORD");
        if (!url.matches(ALLOWED_DATABASES)) {
            throw new IllegalStateException("Question Bank PostgreSQL test requires its isolated loopback database.");
        }
        if (!TEST_ROLE.equals(username)) {
            throw new IllegalStateException("Question Bank PostgreSQL test requires the dedicated test database role.");
        }

        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            assertTrue(connection.getCatalog().equals("school_os_curriculum_validation_20261223")
                    || connection.getCatalog().matches("school_os_assessment_it_[0-9]{8}"));
            connection.setAutoCommit(false);
            try {
                JdbcTemplate jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                String expiresAtType = jdbcTemplate.queryForObject("""
                        SELECT data_type
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'question_bank_import_batches'
                          AND column_name = 'expires_at'
                        """, String.class);
                assertEquals("timestamp with time zone", expiresAtType);

                jdbcTemplate.execute("""
                        CREATE TEMP TABLE question_bank_import_batches (
                            id UUID NOT NULL,
                            organization_id UUID NOT NULL,
                            created_by UUID NOT NULL,
                            branch_id UUID,
                            file_name TEXT NOT NULL,
                            file_sha256 TEXT NOT NULL,
                            status VARCHAR(20) NOT NULL,
                            created_at TIMESTAMPTZ NOT NULL,
                            expires_at TIMESTAMPTZ NOT NULL
                        ) ON COMMIT DROP
                        """);
                jdbcTemplate.execute("""
                        CREATE TEMP TABLE question_bank_import_rows (
                            batch_id UUID NOT NULL,
                            organization_id UUID NOT NULL,
                            row_number INTEGER NOT NULL,
                            payload_json JSONB NOT NULL,
                            errors_json JSONB NOT NULL,
                            duplicate_candidates_json JSONB NOT NULL,
                            status VARCHAR(20) NOT NULL
                        ) ON COMMIT DROP
                        """);

                UUID organizationId = UUID.randomUUID();
                UUID otherOrganizationId = UUID.randomUUID();
                UUID userId = UUID.randomUUID();
                OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
                UUID expiredPreview = insertBatch(
                        jdbcTemplate, organizationId, userId, "PREVIEWED", now.minusHours(25), now.minusHours(1));
                UUID activePreview = insertBatch(
                        jdbcTemplate, organizationId, userId, "PREVIEWED", now, now.plusHours(24));
                UUID foreignPreview = insertBatch(
                        jdbcTemplate, otherOrganizationId, userId, "PREVIEWED", now.minusHours(25), now.minusHours(1));
                UUID confirmedBatch = insertBatch(
                        jdbcTemplate, organizationId, userId, "CONFIRMED", now.minusHours(25), now.minusHours(1));

                assertEquals(1, jdbcTemplate.update(CLEANUP_SQL, organizationId, now));
                assertEquals(0, countBatch(jdbcTemplate, expiredPreview));
                assertEquals(1, countBatch(jdbcTemplate, activePreview));
                assertEquals(1, countBatch(jdbcTemplate, foreignPreview));
                assertEquals(1, countBatch(jdbcTemplate, confirmedBatch));

                UUID newPreview = UUID.randomUUID();
                OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);
                OffsetDateTime expiresAt = createdAt.plusHours(24);
                assertEquals(1, jdbcTemplate.update("""
                        INSERT INTO question_bank_import_batches
                            (id, organization_id, created_by, branch_id, file_name, file_sha256, status, created_at, expires_at)
                        VALUES (?, ?, ?, ?, ?, ?, 'PREVIEWED', ?, ?)
                        """, newPreview, organizationId, userId, null, "preview.csv", "hash",
                        createdAt, expiresAt));
                assertEquals(1, jdbcTemplate.update("""
                        INSERT INTO question_bank_import_rows
                            (batch_id, organization_id, row_number, payload_json, errors_json,
                             duplicate_candidates_json, status)
                        VALUES (?, ?, ?, '{}'::jsonb, '[]'::jsonb, '[]'::jsonb, 'VALID')
                        """, newPreview, organizationId, 2));
                assertEquals(1, countBatch(jdbcTemplate, newPreview));
                assertEquals("PREVIEWED", jdbcTemplate.queryForObject(
                        "SELECT status FROM question_bank_import_batches WHERE id = ?", String.class, newPreview));
                assertEquals(1, jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM question_bank_import_rows WHERE batch_id = ?",
                        Integer.class, newPreview));
            } finally {
                connection.rollback();
            }
        }
    }

    private static UUID insertBatch(
            JdbcTemplate jdbcTemplate,
            UUID organizationId,
            UUID userId,
            String status,
            OffsetDateTime createdAt,
            OffsetDateTime expiresAt) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO question_bank_import_batches
                    (id, organization_id, created_by, file_name, file_sha256, status, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, organizationId, userId, "test.csv", "hash", status, createdAt, expiresAt);
        return id;
    }

    private static int countBatch(JdbcTemplate jdbcTemplate, UUID batchId) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM question_bank_import_batches WHERE id = ?", Integer.class, batchId);
    }

    private static String requiredEnvironmentVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must point to the isolated Question Bank test database.");
        }
        return value;
    }
}
