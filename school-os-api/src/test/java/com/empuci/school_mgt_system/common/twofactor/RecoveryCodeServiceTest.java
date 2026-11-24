package com.empuci.school_mgt_system.common.twofactor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RecoveryCodeServiceTest {

    private RecoveryCodeService service;

    @BeforeEach
    void setUp() {
        service = new RecoveryCodeService();
    }

    @Test
    void generatesRequestedNumberOfGroupedCodes() {
        List<String> codes = service.generate(10);

        assertThat(codes).hasSize(10);
        assertThat(codes).allSatisfy(code -> {
            assertThat(code).hasSize(11);
            assertThat(code.charAt(5)).isEqualTo('-');
            assertThat(service.looksLikeRecoveryCode(code)).isTrue();
        });
        assertThat(codes).doesNotHaveDuplicates();
    }

    @Test
    void hashIsStableAndVerifies() {
        String code = service.generate(1).get(0);
        String salt = service.newSalt();

        String hash = service.hash(code, salt);

        assertThat(hash).isEqualTo(service.hash(code, salt));
        assertThat(service.matches(code, salt, hash)).isTrue();
        assertThat(service.matches(service.normalize(code).toLowerCase(), salt, hash)).isTrue();
        assertThat(service.matches("WRONGCODE1", salt, hash)).isFalse();
    }

    @Test
    void sameCodeWithDifferentSaltHashesDifferently() {
        String code = service.generate(1).get(0);

        assertThat(service.hash(code, service.newSalt()))
                .isNotEqualTo(service.hash(code, service.newSalt()));
    }

    @Test
    void hashDoesNotContainPlaintextCode() {
        String code = service.generate(1).get(0);

        String hash = service.hash(code, service.newSalt());

        assertThat(hash).doesNotContain(service.normalize(code));
    }

    @Test
    void distinguishesRecoveryCodesFromTotpCodes() {
        assertThat(service.looksLikeRecoveryCode("123456")).isFalse();
        assertThat(service.looksLikeRecoveryCode("AAAAA-BBBBB")).isTrue();
        assertThat(service.normalize(" aaaaa bbbbb ")).isEqualTo("AAAAABBBBB");
    }
}
