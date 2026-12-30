package com.empuci.school_mgt_system.modules.gate.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class PickupCredentialMigrationContractTest {

    @Test
    void addsOnlyNullableCiphertextForExistingCredentialRows() throws Exception {
        Path migration = Path.of("src/main/resources/db/migration/V121__encrypt_retrievable_pickup_credential_secrets.sql");

        assertThat(Files.readString(migration))
                .contains("ALTER TABLE pickup_credentials")
                .contains("ADD COLUMN encrypted_secret VARCHAR(512)")
                .doesNotContain("NOT NULL", "UPDATE ", "DROP ", "DELETE ");
    }
}
