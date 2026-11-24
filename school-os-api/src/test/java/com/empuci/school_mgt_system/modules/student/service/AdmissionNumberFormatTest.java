package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdmissionNumberFormatTest {

    private final AdmissionNumberFormat formatter = new AdmissionNumberFormat();

    private AdmissionConfig config(String format) {
        AdmissionConfig config = new AdmissionConfig();
        config.setFormat(format);
        config.setAdmissionNumberPrefix("SCH");
        config.setAdmissionNumberSeparator("-");
        config.setPaddingLength(4);
        config.setCurrentSequenceCounter(4);
        config.setSequenceReset("NEVER");
        return config;
    }

    @Test
    void rendersTheLegacyFormatExactlyAsBefore() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");

        assertEquals("SCH-2026-0004", formatter.render(config, 2026, null));
        assertFalse(formatter.usesBranch(config));
    }

    @Test
    void rendersTheBranchCodeWhenConfigured() {
        AdmissionConfig config = config("{PREFIX}-{BRANCH}-{YEAR}-{SEQ}");

        assertEquals("SCH-MAIN-2026-0004", formatter.render(config, 2026, "MAIN"));
        assertTrue(formatter.usesBranch(config));
    }

    @Test
    void respectsCustomTokenOrderAndSeparators() {
        AdmissionConfig config = config("{YEAR}/{BRANCH}/{SEQ}");

        assertEquals("2026/MAIN/0004", formatter.render(config, 2026, "MAIN"));
    }

    @Test
    void fallsBackToTheDefaultFormatWhenSeqIsMissing() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{BRANCH}");

        assertEquals("SCH-2026-0004", formatter.render(config, 2026, "MAIN"));
    }

    @Test
    void leavesUnknownTokensLiteralWhenRenderingAnOldStoredConfig() {
        AdmissionConfig config = config("{PREFIX}-{FOO}-{SEQ}");

        assertEquals("SCH-{FOO}-0004", formatter.render(config, 2026, null));
    }

    @Test
    void acceptsAllSupportedTokensWhenSaving() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");

        assertDoesNotThrow(() -> formatter.validateSyntax(config));
    }

    @Test
    void rejectsAFormatWithoutSeqWhenSaving() {
        AdmissionConfig config = config("{PREFIX}-{BRANCH}");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> formatter.validateSyntax(config));
        assertTrue(error.getMessage().contains("{SEQ}"));
    }

    @Test
    void rejectsUnsupportedTokensWhenSaving() {
        AdmissionConfig config = config("{PREFIX}-{FOO}-{SEQ}");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> formatter.validateSyntax(config));
        assertTrue(error.getMessage().contains("{FOO}"));
    }

    @Test
    void rejectsMalformedBracesWhenSaving() {
        AdmissionConfig config = config("{PREFIX}-{SEQ");

        assertThrows(IllegalArgumentException.class, () -> formatter.validateSyntax(config));
    }

    @Test
    void normalWorstCaseLengthPasses() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");

        assertDoesNotThrow(() -> formatter.validateMaximumLength(config));
    }

    @Test
    void worstCaseUsesTheMaximumBranchCodeLength() {
        AdmissionConfig config = config("{PREFIX}-{BRANCH}-{YEAR}-{SEQ}");

        String worstCase = formatter.renderWorstCase(config);

        assertTrue(worstCase.contains("X".repeat(AdmissionNumberFormat.BRANCH_CODE_MAX_LENGTH)));
        assertEquals(3 + 1 + 20 + 1 + 4 + 1 + 4, worstCase.length());
    }

    @Test
    void rejectsAFormatThatCanExceedTheDatabaseColumn() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        config.setPaddingLength(90);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> formatter.validateMaximumLength(config));
        assertTrue(error.getMessage().contains("maximum is 100"));
    }

    @Test
    void worstCaseAccountsForTheConfiguredPrefix() {
        AdmissionConfig config = config("{PREFIX}-{YEAR}-{SEQ}");
        config.setAdmissionNumberPrefix("P".repeat(95));

        assertThrows(IllegalArgumentException.class, () -> formatter.validateMaximumLength(config));
    }

    @Test
    void rejectsAnAbsurdSequencePaddingWithoutBuildingAHugeString() {
        AdmissionConfig config = config("{SEQ}");
        config.setPaddingLength(5_000);

        assertThrows(IllegalArgumentException.class, () -> formatter.validateMaximumLength(config));
    }

    @Test
    void generatedLengthGuardRejectsNumbersOverOneHundredCharacters() {
        assertDoesNotThrow(() -> formatter.assertGeneratedLength("A".repeat(100)));
        assertThrows(IllegalStateException.class,
                () -> formatter.assertGeneratedLength("A".repeat(101)));
    }

    @Test
    void branchCodeRulesMatchTheDatabaseAndApiRules() {
        assertTrue(AdmissionNumberFormat.isValidBranchCode("MAIN"));
        assertTrue(AdmissionNumberFormat.isValidBranchCode("A-1"));
        assertFalse(AdmissionNumberFormat.isValidBranchCode("main"));
        assertFalse(AdmissionNumberFormat.isValidBranchCode("A B"));
        assertFalse(AdmissionNumberFormat.isValidBranchCode("---"));
        assertFalse(AdmissionNumberFormat.isValidBranchCode("A".repeat(21)));
        assertFalse(AdmissionNumberFormat.isValidBranchCode(null));
    }

    @Test
    void branchCodesAreTrimmedAndUppercased() {
        assertEquals("MAIN", AdmissionNumberFormat.normalizeBranchCode("  main  "));
        assertNull(AdmissionNumberFormat.normalizeBranchCode("   "));
        assertNull(AdmissionNumberFormat.normalizeBranchCode(null));
    }
}
