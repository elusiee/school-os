package com.empuci.school_mgt_system.modules.gate.service;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PickupCredentialSecretCipherTest {

    private final PickupCredentialSecretCipher cipher =
            new PickupCredentialSecretCipher("test-pickup-credential-hmac-key-material-32-bytes");

    @Test
    void encryptsAndDecryptsSecretWithScopedAssociatedData() {
        String associatedData = PickupCredentialSecretCipher.associatedData(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "AB12CD");

        String encrypted = cipher.encrypt("004271", associatedData);

        assertThat(encrypted).startsWith("v1:").doesNotContain("004271");
        assertThat(cipher.decrypt(encrypted, associatedData)).isEqualTo("004271");
    }

    @Test
    void rejectsDifferentAssociatedDataAndMissingPersistentKey() {
        String encrypted = cipher.encrypt("004271", "organization-a");

        assertThatThrownBy(() -> cipher.decrypt(encrypted, "organization-b"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new PickupCredentialSecretCipher("").encrypt("004271", "scope"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");
    }
}
