package com.empuci.school_mgt_system.common.twofactor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.OptionalLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TotpServiceTest {

    /** RFC 6238 Appendix B test secret: ASCII "12345678901234567890". */
    private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    private TwoFactorProperties properties;
    private TotpService totp;

    @BeforeEach
    void setUp() {
        properties = new TwoFactorProperties();
        properties.setIssuer("School OS");
        properties.setDigits(8);
        properties.setPeriodSeconds(30);
        properties.setWindow(1);
        totp = new TotpService(properties);
    }

    @Test
    void matchesRfc6238Sha1Vectors() {
        assertThat(totp.codeForStep(RFC_SECRET, 59L / 30)).isEqualTo("94287082");
        assertThat(totp.codeForStep(RFC_SECRET, 1111111109L / 30)).isEqualTo("07081804");
        assertThat(totp.codeForStep(RFC_SECRET, 1111111111L / 30)).isEqualTo("14050471");
        assertThat(totp.codeForStep(RFC_SECRET, 1234567890L / 30)).isEqualTo("89005924");
        assertThat(totp.codeForStep(RFC_SECRET, 2000000000L / 30)).isEqualTo("69279037");
        assertThat(totp.codeForStep(RFC_SECRET, 20000000000L / 30)).isEqualTo("65353130");
    }

    @Test
    void generates160BitBase32Secret() {
        String secret = totp.generateSecret();

        assertThat(secret).hasSize(32);
        assertThat(secret).matches("[A-Z2-7]+");
        assertThat(TotpService.decodeBase32(secret)).hasSize(20);
    }

    @Test
    void provisioningUriDescribesGoogleAuthenticatorParameters() {
        String uri = totp.provisioningUri("user+teacher@school.test", "ABCDEF");

        assertThat(uri).startsWith("otpauth://totp/");
        assertThat(uri).contains("secret=ABCDEF");
        assertThat(uri).contains("algorithm=SHA1");
        assertThat(uri).contains("digits=8");
        assertThat(uri).contains("period=30");
        assertThat(uri).contains("issuer=School%20OS");
    }

    @Test
    void acceptsCodesInsideTheDriftWindowOnly() {
        properties.setDigits(6);
        String secret = totp.generateSecret();
        long step = 5000;
        String codeAtStep = totp.codeForStep(secret, step);

        assertThat(totp.verifyAt(secret, codeAtStep, step, null)).isEqualTo(OptionalLong.of(step));
        assertThat(totp.verifyAt(secret, codeAtStep, step + 1, null)).isEqualTo(OptionalLong.of(step));
        assertThat(totp.verifyAt(secret, codeAtStep, step - 1, null)).isEqualTo(OptionalLong.of(step));
        assertThat(totp.verifyAt(secret, codeAtStep, step + 2, null)).isEmpty();
        assertThat(totp.verifyAt(secret, codeAtStep, step - 2, null)).isEmpty();
    }

    @Test
    void rejectsAlreadyAcceptedTimeStep() {
        properties.setDigits(6);
        String secret = totp.generateSecret();
        long step = 7000;
        String code = totp.codeForStep(secret, step);

        assertThat(totp.verifyAt(secret, code, step, step)).isEmpty();
        assertThat(totp.verifyAt(secret, code, step, step - 5)).isEqualTo(OptionalLong.of(step));
    }

    @Test
    void toleratesSpacingAndHyphensButRejectsMalformedInput() {
        properties.setDigits(6);
        String secret = totp.generateSecret();
        long step = 8000;
        String code = totp.codeForStep(secret, step);
        String formatted = code.substring(0, 3) + " " + code.substring(3);

        assertThat(totp.verifyAt(secret, formatted, step, null)).isEqualTo(OptionalLong.of(step));
        assertThat(totp.verifyAt(secret, "abc123", step, null)).isEmpty();
        assertThat(totp.verifyAt(secret, "12345", step, null)).isEmpty();
        assertThat(totp.verifyAt(secret, null, step, null)).isEmpty();
    }

    @Test
    void rejectsInvalidBase32Secret() {
        assertThatThrownBy(() -> TotpService.decodeBase32("NOT*BASE32"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void base32RoundTripsArbitraryBytes() {
        byte[] bytes = new byte[] {0, 1, 2, (byte) 0xff, 42, 127};

        assertThat(TotpService.decodeBase32(TotpService.encodeBase32(bytes))).isEqualTo(bytes);
    }

    @Test
    void derivesStepFromConfiguredPeriod() {
        properties.setPeriodSeconds(60);

        assertThat(totp.stepAt(Instant.ofEpochSecond(120))).isEqualTo(2);
        assertThat(totp.stepAt(Instant.ofEpochSecond(119))).isEqualTo(1);
    }
}
