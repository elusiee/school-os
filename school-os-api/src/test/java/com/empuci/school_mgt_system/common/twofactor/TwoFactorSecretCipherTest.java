package com.empuci.school_mgt_system.common.twofactor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TwoFactorSecretCipherTest {

    private static final String KEY =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef"
                    .getBytes(StandardCharsets.US_ASCII));

    private TwoFactorProperties properties;

    @BeforeEach
    void setUp() {
        properties = new TwoFactorProperties();
        properties.setEnabled(true);
        properties.setEncryptionKey(KEY);
    }

    @Test
    void encryptsAndDecryptsWithBoundAad() {
        TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);

        String stored = cipher.encrypt("JBSWY3DPEHPK3PXP", "school-user:abc");

        assertThat(stored).startsWith("v1:");
        assertThat(stored).doesNotContain("JBSWY3DPEHPK3PXP");
        assertThat(cipher.decrypt(stored, "school-user:abc")).isEqualTo("JBSWY3DPEHPK3PXP");
    }

    @Test
    void usesFreshNoncePerEncryption() {
        TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);

        String first = cipher.encrypt("samesame", "aad");
        String second = cipher.encrypt("samesame", "aad");

        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first, "aad")).isEqualTo("samesame");
        assertThat(cipher.decrypt(second, "aad")).isEqualTo("samesame");
    }

    @Test
    void refusesCiphertextBoundToAnotherAccount() {
        TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);
        String stored = cipher.encrypt("secret", "school-user:one");

        assertThatThrownBy(() -> cipher.decrypt(stored, "school-user:two"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesTamperedPayload() {
        TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);
        String stored = cipher.encrypt("secret", "aad");
        char last = stored.charAt(stored.length() - 1);
        String tampered = stored.substring(0, stored.length() - 1) + (last == 'A' ? 'B' : 'A');

        assertThatThrownBy(() -> cipher.decrypt(tampered, "aad"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void wrongKeyFailsSafely() {
        TwoFactorSecretCipher writer = new TwoFactorSecretCipher(properties);
        String stored = writer.encrypt("secret", "aad");

        TwoFactorProperties other = new TwoFactorProperties();
        other.setEnabled(true);
        other.setEncryptionKey(Base64.getEncoder().encodeToString(
                "ffffffffffffffffffffffffffffffff".getBytes(StandardCharsets.US_ASCII)));
        TwoFactorSecretCipher reader = new TwoFactorSecretCipher(other);

        assertThatThrownBy(() -> reader.decrypt(stored, "aad"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesPlaintextRows() {
        TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);

        assertThatThrownBy(() -> cipher.decrypt("JBSWY3DPEHPK3PXP", "aad"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesMissingKeyWhenFeatureIsEnabled() {
        properties.setEncryptionKey(null);

        assertThatThrownBy(() -> new TwoFactorSecretCipher(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TWO_FACTOR_ENCRYPTION_KEY");
    }

    @Test
    void refusesWrongSizedKey() {
        properties.setEncryptionKey(
                Base64.getEncoder().encodeToString(new byte[16]));

        assertThatThrownBy(() -> new TwoFactorSecretCipher(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void refusesNonBase64Key() {
        properties.setEncryptionKey("not base64 !!!");

        assertThatThrownBy(() -> new TwoFactorSecretCipher(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
    }

    @Test
    void allowsStartupWithoutKeyWhenFeatureIsDisabled() {
        properties.setEnabled(false);
        properties.setEncryptionKey(null);

        TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);

        assertThat(cipher.decrypt(cipher.encrypt("value", "aad"), "aad")).isEqualTo("value");
    }
}
