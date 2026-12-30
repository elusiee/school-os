package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.gate.dto.request.GateSettingsUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GatePickupCredentialLengthValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void defaultsPickupCodesAndSecretsToSixCharacters() {
        GateConfiguration configuration = GateConfiguration.builder().build();

        assertThat(configuration.getPickupCredentialCodeLength()).isEqualTo(6);
        assertThat(configuration.getPickupCredentialSecretLength()).isEqualTo(6);
    }

    @Test
    void acceptsCredentialLengthsFromSixThroughTwelve() {
        for (int length : new int[]{6, 12}) {
            GateSettingsUpdateRequest request = request(length, length);
            assertThat(validator.validate(request)).isEmpty();
        }
    }

    @Test
    void rejectsConfiguredCredentialLengthsOutsideSixThroughTwelve() {
        assertThat(validator.validate(request(5, 6))
                        .stream().map(violation -> violation.getPropertyPath().toString()))
                .containsExactly("pickupCredentialCodeLength");
        assertThat(validator.validate(request(6, 13))
                        .stream().map(violation -> violation.getPropertyPath().toString()))
                .containsExactly("pickupCredentialSecretLength");
    }

    private GateSettingsUpdateRequest request(int codeLength, int secretLength) {
        return new GateSettingsUpdateRequest(
                null, null, null, null, null, null, null, codeLength, secretLength,
                null, null, null, null, null, null);
    }
}
