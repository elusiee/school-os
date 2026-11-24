package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdmissionConfigValidatorTest {

    private final UUID organizationId = UUID.randomUUID();

    private BranchRepository branchRepository;
    private AdmissionConfigValidator validator;

    @BeforeEach
    void setUp() {
        branchRepository = mock(BranchRepository.class);
        validator = new AdmissionConfigValidator(branchRepository, new AdmissionNumberFormat());
    }

    private AdmissionConfig branchConfig() {
        AdmissionConfig config = new AdmissionConfig();
        config.setFormat("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        config.setAdmissionNumberPrefix("SCH");
        config.setAdmissionNumberSeparator("-");
        config.setPaddingLength(4);
        config.setEnabled(true);
        return config;
    }

    private Branch branch(String name, String code) {
        return Branch.builder().name(name).code(code).build();
    }

    @Test
    void acceptsABranchFormatWhenEveryCampusHasACode() {
        when(branchRepository.findByOrganizationId(organizationId))
                .thenReturn(List.of(branch("Main Campus", "MAIN"), branch("Aba Campus", "ABA")));

        assertDoesNotThrow(() -> validator.validate(branchConfig(), organizationId));
    }

    @Test
    void rejectsABranchFormatWhenACampusHasNoCode() {
        when(branchRepository.findByOrganizationId(organizationId))
                .thenReturn(List.of(branch("Main Campus", "MAIN"), branch("Aba Campus", null)));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> validator.validate(branchConfig(), organizationId));
        assertTrue(error.getMessage().contains("Aba Campus"));
        assertFalse(error.getMessage().contains("Main Campus"));
    }

    @Test
    void rejectsAnInvalidStoredBranchCode() {
        when(branchRepository.findByOrganizationId(organizationId))
                .thenReturn(List.of(branch("Main Campus", "main")));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> validator.validate(branchConfig(), organizationId));
        assertTrue(error.getMessage().contains("Main Campus"));
        assertTrue(error.getMessage().contains("invalid branch code"));
    }

    @Test
    void doesNotRequireBranchCodesWhenAutomaticNumberingIsDisabled() {
        AdmissionConfig config = branchConfig();
        config.setEnabled(false);

        assertDoesNotThrow(() -> validator.validate(config, organizationId));
        verifyNoInteractions(branchRepository);
    }

    @Test
    void doesNotRequireBranchCodesWhenTheFormatHasNoBranchToken() {
        AdmissionConfig config = branchConfig();
        config.setFormat("{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");

        assertDoesNotThrow(() -> validator.validate(config, organizationId));
        verifyNoInteractions(branchRepository);
    }

    @Test
    void rejectsUnsupportedTokensBeforeLookingAtBranches() {
        AdmissionConfig config = branchConfig();
        config.setFormat("{PREFIX}-{FOO}-{SEQ}");

        assertThrows(IllegalArgumentException.class, () -> validator.validate(config, organizationId));
        verifyNoInteractions(branchRepository);
    }

    @Test
    void rejectsAFormatThatCanExceedTheColumnAtSaveTime() {
        AdmissionConfig config = branchConfig();
        config.setPaddingLength(90);
        when(branchRepository.findByOrganizationId(organizationId))
                .thenReturn(List.of(branch("Main Campus", "MAIN")));

        assertThrows(IllegalArgumentException.class, () -> validator.validate(config, organizationId));
    }
}
