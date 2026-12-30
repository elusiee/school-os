package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCodeFormat;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateCodePolicyRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssessmentCandidateCodeServiceTest {

    private static final String TEST_KEY = "test-only-candidate-code-key-32-bytes-minimum";

    @Test
    void generatesDefaultSixCharacterAlphanumericCodesWithoutConfusingCharacters() {
        var service = new AssessmentCandidateCodeService(TEST_KEY);

        for (int attempt = 0; attempt < 500; attempt++) {
            String code = service.generate(AssessmentCandidateCodeFormat.ALPHANUMERIC);
            assertThat(code).matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}");
        }
    }

    @Test
    void generatesConfiguredLengthAndValidatesItWithinTheSupportedRange() {
        var service = new AssessmentCandidateCodeService(TEST_KEY);

        String code = service.generate(AssessmentCandidateCodeFormat.ALPHANUMERIC, 12);

        assertThat(code).matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}");
        assertThat(service.hasValidFormat(code, AssessmentCandidateCodeFormat.ALPHANUMERIC, 12)).isTrue();
        assertThat(service.hasValidFormat(code, AssessmentCandidateCodeFormat.ALPHANUMERIC, 11)).isFalse();
        assertThatThrownBy(() -> service.generate(AssessmentCandidateCodeFormat.ALPHANUMERIC, 13))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.hasValidFormat(code, AssessmentCandidateCodeFormat.ALPHANUMERIC, 13)).isFalse();
    }

    @Test
    void validatesConfiguredLengthBounds() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();

            assertThat(validator.validate(
                    new AssessmentCandidateCodePolicyRequest(AssessmentCandidateCodeFormat.ALPHANUMERIC, 5)))
                    .isNotEmpty();
            assertThat(validator.validate(
                    new AssessmentCandidateCodePolicyRequest(AssessmentCandidateCodeFormat.ALPHANUMERIC, 13)))
                    .isNotEmpty();
            assertThat(validator.validate(
                    new AssessmentCandidateCodePolicyRequest(AssessmentCandidateCodeFormat.ALPHANUMERIC, 6)))
                    .isEmpty();
            assertThat(validator.validate(
                    new AssessmentCandidateCodePolicyRequest(AssessmentCandidateCodeFormat.ALPHANUMERIC, 12)))
                    .isEmpty();
        }
    }

    @Test
    void generatesSixDigitCodesIncludingLeadingZeroesAsValidInput() {
        var service = new AssessmentCandidateCodeService(TEST_KEY);

        String code = service.generate(AssessmentCandidateCodeFormat.NUMERIC);

        assertThat(code).matches("[0-9]{6}");
        assertThat(service.hasValidFormat("001234", AssessmentCandidateCodeFormat.NUMERIC)).isTrue();
        assertThat(service.hasValidFormat("00123", AssessmentCandidateCodeFormat.NUMERIC)).isFalse();
    }

    @Test
    void normalizesAlphanumericInputAndRejectsCrossFormatOrConfusingCharacters() {
        var service = new AssessmentCandidateCodeService(TEST_KEY);

        assertThat(service.normalize("  k7m4px ")).isEqualTo("K7M4PX");
        assertThat(service.hasValidFormat("K7M4PX", AssessmentCandidateCodeFormat.ALPHANUMERIC)).isTrue();
        assertThat(service.hasValidFormat("K7M0PX", AssessmentCandidateCodeFormat.ALPHANUMERIC)).isFalse();
        assertThat(service.hasValidFormat("K7M4PX", AssessmentCandidateCodeFormat.NUMERIC)).isFalse();
    }

    @Test
    void protectsCodesWithKeyedHmacRatherThanPlainSha256() throws Exception {
        var service = new AssessmentCandidateCodeService(TEST_KEY);
        String code = "K7M4PX";
        String sha256 = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));

        assertThat(service.hash(code)).hasSize(64).isNotEqualTo(sha256);
        assertThat(service.hash(code)).isEqualTo(service.hash(code));
        assertThat(new AssessmentCandidateCodeService(TEST_KEY + "other").hash(code))
                .isNotEqualTo(service.hash(code));
    }

    @Test
    void failsClosedWhenTheDedicatedHmacKeyIsMissingOrTooShort() {
        assertThatThrownBy(() -> new AssessmentCandidateCodeService("").hash("K7M4PX"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new AssessmentCandidateCodeService("short").hash("K7M4PX"))
                .isInstanceOf(IllegalStateException.class);
    }
}
