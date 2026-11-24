package com.empuci.school_mgt_system.modules.forms.validation;

import com.empuci.school_mgt_system.modules.forms.enums.FieldType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldDefinitionRulesTest {

    private static FieldDefinitionRules.Normalized normalize(FieldType type, String label, String help,
                                                             Integer minLen, Integer maxLen, String minV,
                                                             String maxV, String pattern, List<String> options) {
        return FieldDefinitionRules.normalize(type, label, help, minLen, maxLen,
                minV == null ? null : new BigDecimal(minV), maxV == null ? null : new BigDecimal(maxV),
                pattern, options);
    }

    private static CustomFieldValidationException rejected(FieldType type, String label, Integer minLen,
                                                           Integer maxLen, String minV, String maxV,
                                                           String pattern, List<String> options) {
        return assertThrows(CustomFieldValidationException.class,
                () -> normalize(type, label, null, minLen, maxLen, minV, maxV, pattern, options));
    }

    @Test
    void validTextFieldIsAcceptedAndCleaned() {
        var n = normalize(FieldType.TEXT, "  Home  address ", "  Where you live  ", 2, 100, null, null,
                "[A-Za-z ]+", null);
        assertEquals("Home  address", n.label());
        assertEquals("Where you live", n.helpText());
        assertEquals(2, n.minLength());
        assertEquals(100, n.maxLength());
    }

    @Test
    void labelAndHelpTextMarkupIsRejected() {
        assertTrue(rejected(FieldType.TEXT, "<script>alert(1)</script>", null, null, null, null, null, null)
                .getErrors().containsKey("label"));
        var ex = assertThrows(CustomFieldValidationException.class, () -> normalize(FieldType.TEXT, "Ok",
                "<img src=x onerror=alert(1)>", null, null, null, null, null, null));
        assertTrue(ex.getErrors().containsKey("helpText"));
    }

    @Test
    void blankLabelIsRejected() {
        assertTrue(rejected(FieldType.TEXT, "   ", null, null, null, null, null, null).getErrors().containsKey("label"));
        assertTrue(rejected(FieldType.TEXT, null, null, null, null, null, null, null).getErrors().containsKey("label"));
    }

    @Test
    void selectNeedsCleanUniqueOptions() {
        assertTrue(rejected(FieldType.SELECT, "Blood group", null, null, null, null, null, null)
                .getErrors().containsKey("options"));
        assertTrue(rejected(FieldType.SELECT, "Blood group", null, null, null, null, null, List.of())
                .getErrors().containsKey("options"));
        assertTrue(rejected(FieldType.SELECT, "Blood group", null, null, null, null, null, List.of("A", "A"))
                .getErrors().containsKey("options"));
        assertTrue(rejected(FieldType.SELECT, "Blood group", null, null, null, null, null, List.of("A", " "))
                .getErrors().containsKey("options"));
        assertTrue(rejected(FieldType.SELECT, "Blood group", null, null, null, null, null,
                List.of("A", "<b>B</b>")).getErrors().containsKey("options"));
        assertTrue(rejected(FieldType.MULTI_SELECT, "Tags", null, null, null, null, null,
                java.util.Collections.nCopies(51, "x")).getErrors().containsKey("options"));
        var ok = normalize(FieldType.SELECT, "Blood group", null, null, null, null, null, null,
                List.of(" A ", "B", "AB", "O"));
        assertEquals(List.of("A", "B", "AB", "O"), ok.options());
    }

    @Test
    void optionsOnNonChoiceFieldsAreRejected() {
        assertTrue(rejected(FieldType.TEXT, "Name", null, null, null, null, null, List.of("a"))
                .getErrors().containsKey("options"));
    }

    @Test
    void settingsThatDoNotApplyToTheTypeAreRejected() {
        assertTrue(rejected(FieldType.NUMBER, "Age", 1, null, null, null, null, null).getErrors().containsKey("minLength"));
        assertTrue(rejected(FieldType.TEXT, "Name", null, null, "1", null, null, null).getErrors().containsKey("minValue"));
        assertTrue(rejected(FieldType.NUMBER, "Age", null, null, null, null, "[0-9]+", null).getErrors().containsKey("pattern"));
        assertTrue(rejected(FieldType.EMAIL, "Mail", null, 50, null, null, null, null).getErrors().containsKey("maxLength"));
    }

    @Test
    void limitsMustBeConsistent() {
        assertTrue(rejected(FieldType.TEXT, "Name", 10, 5, null, null, null, null).getErrors().containsKey("minLength"));
        assertTrue(rejected(FieldType.TEXT, "Name", null, 501, null, null, null, null).getErrors().containsKey("maxLength"));
        assertTrue(rejected(FieldType.TEXTAREA, "Bio", null, 5001, null, null, null, null).getErrors().containsKey("maxLength"));
        assertEquals(5000, normalize(FieldType.TEXTAREA, "Bio", null, null, 5000, null, null, null, null).maxLength());
        assertTrue(rejected(FieldType.NUMBER, "Age", null, null, "10", "5", null, null).getErrors().containsKey("minValue"));
        assertTrue(rejected(FieldType.NUMBER, "Age", null, null, "1e30", null, null, null).getErrors().containsKey("minValue"));
    }

    @Test
    void unsafePatternIsRejectedAtDefinitionTime() {
        assertTrue(rejected(FieldType.TEXT, "Code", null, null, null, null, "(a+)+$", null)
                .getErrors().containsKey("pattern"));
    }

    @Test
    void blankPatternIsTreatedAsNoPattern() {
        var n = normalize(FieldType.TEXT, "Code", null, null, null, null, null, "   ", null);
        assertNull(n.pattern());
    }

    @Test
    void keysMustFollowTheSafeFormat() {
        assertEquals("blood_group", FieldDefinitionRules.requireValidKey("blood_group"));
        for (String bad : new String[]{null, "", "Blood", "1a", "_a", "a-b", "a b", "__proto__", "a".repeat(65)}) {
            assertThrows(CustomFieldValidationException.class, () -> FieldDefinitionRules.requireValidKey(bad), String.valueOf(bad));
        }
    }
}
