package com.empuci.school_mgt_system.modules.forms.validation;

import com.empuci.school_mgt_system.modules.forms.enums.FieldType;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator.Mode;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator.Result;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicFieldValidatorTest {

    // ---------- helpers ----------

    private static FieldDefinition field(String key, FieldType type, boolean required) {
        return new FieldDefinition(key, "Label " + key, type, required, true, false,
                null, null, null, null, null, null, 0);
    }

    private static FieldDefinition text(String key, Integer min, Integer max, String pattern) {
        return new FieldDefinition(key, "Label " + key, FieldType.TEXT, false, true, false,
                min, max, null, null, pattern, null, 0);
    }

    private static FieldDefinition number(String key, String min, String max) {
        return new FieldDefinition(key, "Label " + key, FieldType.NUMBER, false, true, false, null, null,
                min == null ? null : new BigDecimal(min), max == null ? null : new BigDecimal(max),
                null, null, 0);
    }

    private static FieldDefinition choice(String key, FieldType type, String... options) {
        return new FieldDefinition(key, "Label " + key, type, false, true, false,
                null, null, null, null, null, List.of(options), 0);
    }

    private static FieldDefinition inactive(String key) {
        return new FieldDefinition(key, "Label " + key, FieldType.TEXT, false, false, false,
                null, null, null, null, null, null, 0);
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static Result create(FieldDefinition def, Object value) {
        return DynamicFieldValidator.validate(List.of(def), map(def.key(), value), Mode.CREATE, "customFields");
    }

    private static String error(Result r, String key) {
        return r.errors().get("customFields." + key);
    }

    // ---------- allow-listing ----------

    @Test
    void unknownKeyIsRejected() {
        Result r = DynamicFieldValidator.validate(List.of(field("hobby", FieldType.TEXT, false)),
                map("hobby", "chess", "is_admin", true), Mode.CREATE, "customFields");
        assertFalse(r.isValid());
        assertEquals("Unknown field.", error(r, "is_admin"));
        assertEquals("chess", r.values().get("hobby"));
        assertFalse(r.values().containsKey("is_admin"));
    }

    @Test
    void attackerControlledKeyIsNeverEchoedBack() {
        String evil = "<script>alert(1)</script>";
        Result r = DynamicFieldValidator.validate(List.of(field("hobby", FieldType.TEXT, false)),
                map(evil, "x"), Mode.CREATE, "customFields");
        assertFalse(r.isValid());
        for (String path : r.errors().keySet()) {
            assertFalse(path.contains("script"), "error path leaked attacker text: " + path);
        }
        assertEquals("Unknown field.", r.errors().get("customFields.<invalid-key>"));
    }

    @Test
    void prototypePollutionAndOperatorKeysAreRejected() {
        for (String key : new String[]{"__proto__", "constructor", "$where", "a.b", "A", "1abc", "", " "}) {
            Result r = DynamicFieldValidator.validate(List.of(field("hobby", FieldType.TEXT, false)),
                    map(key, "x"), Mode.CREATE, "customFields");
            assertFalse(r.isValid(), "key should be rejected: '" + key + "'");
            assertTrue(r.values().isEmpty());
        }
    }

    @Test
    void inactiveFieldCountsAsUnknown() {
        Result r = DynamicFieldValidator.validate(List.of(inactive("old_field")),
                map("old_field", "x"), Mode.CREATE, "customFields");
        assertFalse(r.isValid());
        assertEquals("Unknown field.", error(r, "old_field"));
    }

    @Test
    void tooManyKeysIsRejectedBeforeAnyWork() {
        Map<String, Object> big = new HashMap<>();
        for (int i = 0; i < 101; i++) {
            big.put("k" + i, "v");
        }
        Result r = DynamicFieldValidator.validate(List.of(field("hobby", FieldType.TEXT, false)),
                big, Mode.CREATE, "customFields");
        assertFalse(r.isValid());
        assertNotNull(r.errors().get("customFields"));
    }

    @Test
    void nullPayloadIsFineWhenNothingIsRequired() {
        Result r = DynamicFieldValidator.validate(List.of(field("hobby", FieldType.TEXT, false)),
                null, Mode.CREATE, "customFields");
        assertTrue(r.isValid());
        assertTrue(r.values().isEmpty());
    }

    // ---------- required / patch semantics ----------

    @Test
    void requiredMissingFailsOnCreateButNotOnPatch() {
        FieldDefinition def = field("blood_group", FieldType.TEXT, true);
        assertFalse(DynamicFieldValidator.validate(List.of(def), Map.of(), Mode.CREATE, "customFields").isValid());
        assertTrue(DynamicFieldValidator.validate(List.of(def), Map.of(), Mode.PATCH, "customFields").isValid());
    }

    @Test
    void requiredBlankFails() {
        assertFalse(create(field("a", FieldType.TEXT, true), "   ").isValid());
        assertFalse(create(field("a", FieldType.TEXT, true), null).isValid());
    }

    @Test
    void patchNullOnOptionalFieldClearsItButOnRequiredFails() {
        Result optional = DynamicFieldValidator.validate(List.of(field("a", FieldType.TEXT, false)),
                map("a", null), Mode.PATCH, "customFields");
        assertTrue(optional.isValid());
        assertTrue(optional.cleared().contains("a"));
        Result required = DynamicFieldValidator.validate(List.of(field("a", FieldType.TEXT, true)),
                map("a", null), Mode.PATCH, "customFields");
        assertFalse(required.isValid());
    }

    @Test
    void allErrorsAreReportedTogether() {
        Result r = DynamicFieldValidator.validate(
                List.of(field("a", FieldType.TEXT, true), field("b", FieldType.NUMBER, true)),
                map("b", "not a number", "zzz", 1), Mode.CREATE, "customFields");
        assertEquals(3, r.errors().size()); // zzz unknown, a missing, b wrong type
    }

    // ---------- text and XSS ----------

    @Test
    void textIsTrimmedAndNormalized() {
        Result r = create(field("a", FieldType.TEXT, false), "  Ada\u0000 Lovelace\u200B  ");
        assertTrue(r.isValid());
        assertEquals("Ada Lovelace", r.values().get("a"));
    }

    @Test
    void htmlAndScriptMarkupIsRejected() {
        String[] attacks = {
                "<script>alert(1)</script>",
                "<img src=x onerror=alert(1)>",
                "hello <b>world</b>",
                "</p>",
                "<!-- comment -->",
                "<?php echo 1 ?>",
                "<svg/onload=alert(1)>",
                "<iframe src=//evil></iframe>"
        };
        for (String attack : attacks) {
            Result r = create(field("a", FieldType.TEXT, false), attack);
            assertFalse(r.isValid(), "should reject: " + attack);
            assertTrue(r.values().isEmpty());
        }
    }

    @Test
    void scriptUrlsAtStartAreRejectedButOrdinaryTextWithColonsIsFine() {
        for (String attack : new String[]{"javascript:alert(1)", "  JaVaScRiPt : alert(1)",
                "vbscript:msgbox(1)", "data:text/html,<b>", "data:image/svg+xml;base64,AAA"}) {
            assertFalse(create(field("a", FieldType.TEXT, false), attack).isValid(), attack);
        }
        for (String ok : new String[]{"Data: 5 results", "I <3 school", "if a < b then", "5 > 3", "Tom & Jerry",
                "O'Brien", "Chidi \u00d3kafor", "\u5f20\u4f1f"}) {
            assertTrue(create(field("a", FieldType.TEXT, false), ok).isValid(), ok);
        }
    }

    @Test
    void bidiOverrideAndControlCharactersAreStripped() {
        Result r = create(field("a", FieldType.TEXT, false), "abc\u202Edef\u2066ghi\u0007\u0085jkl");
        assertTrue(r.isValid());
        assertEquals("abcdefghijkl", r.values().get("a"));
    }

    @Test
    void singleLineTextTurnsNewlinesIntoSpacesAndTextareaKeepsThem() {
        assertEquals("line one line two",
                create(field("a", FieldType.TEXT, false), "line one\r\nline two").values().get("a"));
        assertEquals("line one\nline two",
                create(field("a", FieldType.TEXTAREA, false), "line one\r\nline two").values().get("a"));
    }

    @Test
    void textRejectsNonStrings() {
        assertFalse(create(field("a", FieldType.TEXT, false), 123).isValid());
        assertFalse(create(field("a", FieldType.TEXT, false), true).isValid());
        assertFalse(create(field("a", FieldType.TEXT, false), List.of("x")).isValid());
        assertFalse(create(field("a", FieldType.TEXT, false), Map.of("k", "v")).isValid());
    }

    @Test
    void lengthRulesAndHardCeilingsApply() {
        FieldDefinition def = text("a", 3, 5, null);
        assertFalse(create(def, "ab").isValid());
        assertTrue(create(def, "abc").isValid());
        assertTrue(create(def, "abcde").isValid());
        assertFalse(create(def, "abcdef").isValid());
        // configured max above the hard ceiling is still capped at 500
        FieldDefinition loose = text("a", null, 100000, null);
        assertFalse(create(loose, "x".repeat(501)).isValid());
        assertTrue(create(loose, "x".repeat(500)).isValid());
    }

    @Test
    void giantStringIsRejectedCheaply() {
        long start = System.nanoTime();
        Result r = create(field("a", FieldType.TEXT, false), "x".repeat(5_000_000));
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertFalse(r.isValid());
        assertTrue(ms < 1000, "took " + ms + " ms");
    }

    @Test
    void patternIsAFullMatch() {
        FieldDefinition def = text("code", null, null, "[A-Z]{3}-[0-9]{2}");
        assertTrue(create(def, "ABC-12").isValid());
        assertFalse(create(def, "ABC-123").isValid());
        assertFalse(create(def, "xABC-12").isValid());
    }

    // ---------- numbers ----------

    @Test
    void numbersMustBeRealJsonNumbers() {
        FieldDefinition def = number("n", null, null);
        assertFalse(create(def, "5").isValid());
        assertFalse(create(def, true).isValid());
        assertFalse(create(def, List.of(5)).isValid());
        assertEquals(5L, create(def, 5).values().get("n"));
        assertEquals(5L, create(def, 5.0).values().get("n"));
        assertEquals(new BigDecimal("2.5"), create(def, 2.5).values().get("n"));
    }

    @Test
    void numberRangeIsEnforced() {
        FieldDefinition def = number("n", "1", "10");
        assertFalse(create(def, 0).isValid());
        assertTrue(create(def, 1).isValid());
        assertTrue(create(def, 10).isValid());
        assertFalse(create(def, 10.01).isValid());
    }

    @Test
    void nanInfinityAndAbsurdlyLargeNumbersAreRejected() {
        FieldDefinition def = number("n", null, null);
        assertFalse(create(def, Double.NaN).isValid());
        assertFalse(create(def, Double.POSITIVE_INFINITY).isValid());
        assertFalse(create(def, 1e300).isValid());
        assertFalse(create(def, Long.MAX_VALUE).isValid());
        assertFalse(create(def, BigInteger.ONE.shiftLeft(5000)).isValid());
    }

    @Test
    void hugeExponentBigDecimalIsRejectedFastWithoutExpanding() {
        long start = System.nanoTime();
        Result r = create(number("n", null, null), new BigDecimal("1E+999999999"));
        Result r2 = create(number("n", null, null), new BigDecimal("1E-999999999"));
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertFalse(r.isValid());
        assertFalse(r2.isValid());
        assertTrue(ms < 1000, "took " + ms + " ms");
    }

    // ---------- dates, booleans ----------

    @Test
    void datesMustBeStrictIsoAndInRange() {
        FieldDefinition def = field("d", FieldType.DATE, false);
        assertEquals("2024-02-29", create(def, "2024-02-29").values().get("d"));
        for (String bad : new String[]{"2023-02-29", "2024-13-01", "24-01-01", "2024/01/01", "01/01/2024",
                "+12345-01-01", "1800-01-01", "2300-01-01", "2024-01-01T00:00:00", "not a date"}) {
            assertFalse(create(def, bad).isValid(), bad);
        }
        assertFalse(create(def, 20240101).isValid());
    }

    @Test
    void booleansAreNotCoercedFromStrings() {
        FieldDefinition def = field("b", FieldType.BOOLEAN, false);
        assertEquals(Boolean.TRUE, create(def, true).values().get("b"));
        assertEquals(Boolean.FALSE, create(def, false).values().get("b"));
        for (Object bad : new Object[]{"true", "yes", 1, 0, "false"}) {
            assertFalse(create(def, bad).isValid(), String.valueOf(bad));
        }
    }

    // ---------- select ----------

    @Test
    void selectAcceptsOnlyExactOptions() {
        FieldDefinition def = choice("g", FieldType.SELECT, "A", "B", "AB", "O");
        assertTrue(create(def, "AB").isValid());
        assertFalse(create(def, "ab").isValid());
        assertFalse(create(def, "C").isValid());
        assertFalse(create(def, 1).isValid());
        assertFalse(create(def, List.of("A")).isValid());
    }

    @Test
    void multiSelectChecksEveryItemAndRejectsDuplicates() {
        FieldDefinition def = choice("m", FieldType.MULTI_SELECT, "x", "y", "z");
        assertEquals(List.of("x", "z"), create(def, List.of("x", "z")).values().get("m"));
        assertFalse(create(def, List.of("x", "x")).isValid());
        assertFalse(create(def, List.of("x", "nope")).isValid());
        assertFalse(create(def, "x").isValid());
        assertFalse(create(def, List.of("x", 1)).isValid());
        assertFalse(create(def, List.of("x", "y", "z", "x")).isValid());
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            many.add("x");
        }
        assertFalse(create(def, many).isValid());
    }

    // ---------- email / phone / url ----------

    @Test
    void emailIsValidatedAndLowercased() {
        FieldDefinition def = field("e", FieldType.EMAIL, false);
        assertEquals("ada@example.com", create(def, "  Ada@Example.COM ").values().get("e"));
        for (String bad : new String[]{"plain", "a@b", "a@@b.com", "a b@c.com", "a..b@c.com", "<a>@b.com",
                "a@b.com\nBcc: x@y.com", "@b.com", "a@-b.com"}) {
            assertFalse(create(def, bad).isValid(), bad);
        }
        assertFalse(create(def, "a".repeat(250) + "@b.com").isValid());
    }

    @Test
    void phoneUsesTheProjectPhonePattern() {
        FieldDefinition def = field("p", FieldType.PHONE, false);
        assertTrue(create(def, "+234 803 123 4567").isValid());
        assertTrue(create(def, "(0803) 123-4567").isValid());
        assertFalse(create(def, "12345").isValid());
        assertFalse(create(def, "abc1234567").isValid());
        assertFalse(create(def, "1".repeat(40)).isValid());
    }

    @Test
    void urlMustBeHttpOrHttpsWithAHostAndNoCredentials() {
        FieldDefinition def = field("u", FieldType.URL, false);
        assertTrue(create(def, "https://example.com/path?q=1").isValid());
        assertTrue(create(def, "http://example.com").isValid());
        for (String bad : new String[]{"javascript:alert(1)", "ftp://example.com", "//example.com",
                "https://user:pw@example.com", "https://", "example.com", "file:///etc/passwd",
                "https://exa mple.com", "data:text/html,x"}) {
            assertFalse(create(def, bad).isValid(), bad);
        }
    }

    // ---------- size abuse ----------

    @Test
    void totalStoredSizeIsCapped() {
        List<FieldDefinition> defs = new ArrayList<>();
        Map<String, Object> input = new LinkedHashMap<>();
        for (int i = 0; i < 20; i++) {
            defs.add(new FieldDefinition("f" + i, "F" + i, FieldType.TEXTAREA, false, true, false,
                    null, null, null, null, null, null, i));
            input.put("f" + i, "x".repeat(1000));
        }
        Result r = DynamicFieldValidator.validate(defs, input, Mode.CREATE, "customFields");
        assertFalse(r.isValid());
        assertNotNull(r.errors().get("customFields"));
    }

    // ---------- spreadsheet text ----------

    @Test
    void spreadsheetTextIsCoercedToTypedValues() {
        List<FieldDefinition> defs = List.of(number("age", null, null), field("member", FieldType.BOOLEAN, false),
                choice("tags", FieldType.MULTI_SELECT, "a", "b"), field("joined", FieldType.DATE, false));
        Map<String, String> errors = new LinkedHashMap<>();
        Map<String, String> texts = new LinkedHashMap<>();
        texts.put("age", "1,250");
        texts.put("member", "Yes");
        texts.put("tags", "a; b");
        texts.put("joined", "05/03/2020");
        Map<String, Object> raw = DynamicFieldValidator.coerceFromText(defs, texts, "customFields", errors);
        assertTrue(errors.isEmpty());
        Result r = DynamicFieldValidator.validate(defs, raw, Mode.CREATE, "customFields");
        assertTrue(r.isValid());
        assertEquals(1250L, r.values().get("age"));
        assertEquals(Boolean.TRUE, r.values().get("member"));
        assertEquals(List.of("a", "b"), r.values().get("tags"));
        assertEquals("2020-03-05", r.values().get("joined"));
    }

    @Test
    void spreadsheetTextProblemsAreReportedPerColumn() {
        List<FieldDefinition> defs = List.of(number("age", null, null), field("member", FieldType.BOOLEAN, false),
                field("joined", FieldType.DATE, false));
        Map<String, String> errors = new LinkedHashMap<>();
        Map<String, String> texts = new LinkedHashMap<>();
        texts.put("age", "twelve");
        texts.put("member", "maybe");
        texts.put("joined", "31/02/2020");
        DynamicFieldValidator.coerceFromText(defs, texts, "customFields", errors);
        assertEquals(3, errors.size());
        assertNull(errors.get("customFields.other"));
    }

    // ---------- regex safety ----------

    @Test
    void catastrophicPatternsAreRejectedWhenDefined() {
        for (String evil : new String[]{"(a+)+$", "(a*)*b", "(x+x+)+y", "^(\\d+)*$",
                "(.*a){20}", "(?<=a)b", "(a)\\1"}) {
            assertThrows(RuleViolation.class, () -> SafeRegex.assertSafeDefinition(evil), evil);
        }
    }

    @Test
    void reasonablePatternsAreAccepted() {
        for (String ok : new String[]{"[A-Z]{3}-[0-9]{2}", "^[a-z ]+$", "\\d{4}", "(?i)abc|def", "[A-Za-z0-9._-]{1,50}"}) {
            SafeRegex.assertSafeDefinition(ok);
        }
    }

    @Test
    void overlongPatternIsRejected() {
        assertThrows(RuleViolation.class, () -> SafeRegex.assertSafeDefinition("a".repeat(201)));
        assertThrows(RuleViolation.class, () -> SafeRegex.assertSafeDefinition("   "));
        assertThrows(RuleViolation.class, () -> SafeRegex.assertSafeDefinition("([a-z"));
    }

    @Test
    void runtimeMatchingIsTimeBoxedEvenForAPatternThatSlippedIntoTheDatabase() {
        // Simulates a bad pattern stored before the definition-time screening existed.
        long start = System.nanoTime();
        // exhausts the regex engine's stack
        assertThrows(RuleViolation.class, () -> SafeRegex.matches("^(a|aa)+$", "a".repeat(5000) + "!"));
        // polynomial blow-up: only the time budget can stop this one
        assertThrows(RuleViolation.class, () -> SafeRegex.matches("x*x*x*x*x*x*y", "x".repeat(400)));
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertTrue(ms < 3000, "took " + ms + " ms");
    }

    @Test
    void polynomialPatternsAreCaughtByTheDefinitionProbe() {
        assertThrows(RuleViolation.class, () -> SafeRegex.assertSafeDefinition("x*x*x*x*x*x*y"));
    }

    @Test
    void harmlessAlternationRepetitionIsNotRejected() {
        SafeRegex.assertSafeDefinition("^(a|b)+$");
        SafeRegex.assertSafeDefinition("^(?:[A-Za-z]|-)+$");
    }

    @Test
    void validatedValuesAreIndependentOfTheInputMap() {
        Map<String, Object> input = map("a", "hello");
        Result r = DynamicFieldValidator.validate(List.of(field("a", FieldType.TEXT, false)), input,
                Mode.CREATE, "customFields");
        input.put("a", "changed");
        assertEquals("hello", r.values().get("a"));
    }
}
