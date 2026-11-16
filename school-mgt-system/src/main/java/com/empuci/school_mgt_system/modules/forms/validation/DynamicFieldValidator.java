package com.empuci.school_mgt_system.modules.forms.validation;

import com.empuci.school_mgt_system.modules.forms.enums.FieldType;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates an untrusted key/value payload against a school's form definition.
 *
 * <p>Guarantees for everything returned in {@link Result#values()}:
 * <ul>
 *   <li>every key is an ACTIVE field of the definition (strict allow-list; unknown keys are errors);</li>
 *   <li>every value has exactly the type its field declares (no coercion: "5" is not a number);</li>
 *   <li>text is normalized, stripped of control characters, free of markup, and within length rules;</li>
 *   <li>the whole stored map is under {@link #MAX_STORED_BYTES}.</li>
 * </ul>
 * All errors are collected (not just the first) so a client can fix a form in one round trip.
 */
public final class DynamicFieldValidator {

    /** CREATE: required fields must be present. PATCH: absent keys are left untouched. */
    public enum Mode { CREATE, PATCH }

    /**
     * @param values  cleaned, typed values for the keys that were supplied and valid
     * @param cleared (PATCH only) optional keys the caller explicitly emptied
     * @param errors  error message by path, e.g. {@code customFields.blood_group}
     */
    public record Result(Map<String, Object> values, Set<String> cleared, Map<String, String> errors) {
        public boolean isValid() {
            return errors.isEmpty();
        }
    }

    public static final int MAX_FIELDS_PER_FORM = 100;
    public static final int MAX_STORED_BYTES = 16_384;
    public static final int MAX_OPTIONS = 50;
    public static final int MAX_OPTION_LENGTH = 100;
    public static final int HARD_TEXT_MAX = 500;
    public static final int HARD_TEXTAREA_MAX = 5_000;
    public static final int HARD_EMAIL_MAX = 254;
    public static final int HARD_PHONE_MAX = 25;
    public static final int HARD_URL_MAX = 2_048;
    /** Largest absolute number accepted in a NUMBER field. */
    public static final BigDecimal HARD_MAX_NUMBER = new BigDecimal("1000000000000000");

    private static final LocalDate MIN_DATE = LocalDate.of(1900, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(2200, 12, 31);
    // STRICT matters: the default SMART style silently turns 31/02/2020 into 29/02/2020.
    private static final DateTimeFormatter DMY =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    public static final Pattern KEY_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+'-]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");
    private static final Pattern PHONE = Pattern.compile("^[+]?[0-9 ()\\-]{7,25}$");

    private DynamicFieldValidator() {
    }

    // ------------------------------------------------------------------ main entry point

    /**
     * @param defs   the form's fields (inactive ones are ignored and count as unknown)
     * @param raw    the untrusted payload; may be null
     * @param prefix path prefix for error keys, e.g. "customFields" or "answers"
     */
    public static Result validate(List<FieldDefinition> defs, Map<String, ?> raw, Mode mode, String prefix) {
        Map<String, Object> values = new LinkedHashMap<>();
        Set<String> cleared = new LinkedHashSet<>();
        Map<String, String> errors = new LinkedHashMap<>();
        Map<String, ?> input = raw == null ? Map.of() : raw;

        // Cheap guard first: never loop over an attacker-sized map.
        if (input.size() > MAX_FIELDS_PER_FORM) {
            errors.put(prefix, "Too many fields supplied (maximum " + MAX_FIELDS_PER_FORM + ").");
            return new Result(values, cleared, errors);
        }

        Map<String, FieldDefinition> allowed = new LinkedHashMap<>();
        for (FieldDefinition d : defs) {
            if (d.active()) {
                allowed.put(d.key(), d);
            }
        }

        // Strict allow-list: any key that is not an active field is rejected.
        for (String k : input.keySet()) {
            if (k == null || !allowed.containsKey(k)) {
                errors.put(prefix + "." + safeKeyLabel(k), "Unknown field.");
            }
        }

        for (FieldDefinition def : allowed.values()) {
            String path = prefix + "." + def.key();
            if (!input.containsKey(def.key())) {
                if (mode == Mode.CREATE && def.required()) {
                    errors.put(path, def.label() + " is required.");
                }
                continue;
            }
            try {
                Object normalized = normalize(def, input.get(def.key()));
                if (normalized == null) {
                    if (def.required()) {
                        errors.put(path, def.label() + " is required.");
                    } else if (mode == Mode.PATCH) {
                        cleared.add(def.key());
                    }
                } else {
                    values.put(def.key(), normalized);
                }
            } catch (RuleViolation e) {
                errors.put(path, e.getMessage());
            }
        }

        if (errors.isEmpty() && estimateBytes(values) > MAX_STORED_BYTES) {
            errors.put(prefix, "The submitted data is too large.");
        }
        return new Result(values, cleared, errors);
    }

    /**
     * Turns spreadsheet cell text into raw values of the right Java type so they can go through
     * {@link #validate}. Failures are written into {@code errors}.
     */
    public static Map<String, Object> coerceFromText(List<FieldDefinition> defs, Map<String, String> texts,
                                                     String prefix, Map<String, String> errors) {
        Map<String, Object> raw = new LinkedHashMap<>();
        for (FieldDefinition def : defs) {
            if (!def.active()) {
                continue;
            }
            String text = texts.get(def.key());
            if (text == null || text.isBlank()) {
                continue;
            }
            try {
                raw.put(def.key(), fromText(def, text.strip()));
            } catch (RuleViolation e) {
                errors.put(prefix + "." + def.key(), e.getMessage());
            }
        }
        return raw;
    }

    /** Rough upper bound of the JSON size of a values map, used for the 16 KB cap. */
    public static int estimateBytes(Map<String, Object> values) {
        long total = 2;
        for (Map.Entry<String, Object> e : values.entrySet()) {
            total += 8 + (long) e.getKey().length() * 3 + estimateValue(e.getValue());
        }
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    private static long estimateValue(Object v) {
        if (v == null) {
            return 4;
        }
        if (v instanceof String s) {
            return 2L + (long) s.length() * 3;
        }
        if (v instanceof Number) {
            return 32;
        }
        if (v instanceof Boolean) {
            return 5;
        }
        if (v instanceof List<?> list) {
            long total = 2;
            for (Object o : list) {
                total += 1 + estimateValue(o);
            }
            return total;
        }
        return 64;
    }

    private static String safeKeyLabel(String key) {
        if (key != null && key.length() <= 64 && KEY_PATTERN.matcher(key).matches()) {
            return key;
        }
        return "<invalid-key>"; // never echo attacker-controlled text back
    }

    // ------------------------------------------------------------------ per-type rules

    /** Returns the cleaned value, or null when the value is empty (treated as "not provided"). */
    private static Object normalize(FieldDefinition d, Object v) {
        if (v == null) {
            return null;
        }
        return switch (d.type()) {
            case TEXT -> text(d, v, false, HARD_TEXT_MAX);
            case TEXTAREA -> text(d, v, true, HARD_TEXTAREA_MAX);
            case NUMBER -> number(d, v);
            case DATE -> date(d, v);
            case BOOLEAN -> bool(d, v);
            case SELECT -> select(d, v);
            case MULTI_SELECT -> multiSelect(d, v);
            case EMAIL -> email(d, v);
            case PHONE -> phone(d, v);
            case URL -> url(d, v);
        };
    }

    private static String text(FieldDefinition d, Object v, boolean multiline, int hardMax) {
        if (!(v instanceof String s)) {
            throw new RuleViolation(d.label() + " must be text.");
        }
        String cleaned = TextSanitizer.clean(s, multiline, hardMax, d.label());
        if (cleaned.isEmpty()) {
            return null;
        }
        int length = cleaned.codePointCount(0, cleaned.length());
        int max = d.maxLength() == null ? hardMax : Math.min(d.maxLength(), hardMax);
        if (d.minLength() != null && length < d.minLength()) {
            throw new RuleViolation(d.label() + " must be at least " + d.minLength() + " characters.");
        }
        if (length > max) {
            throw new RuleViolation(d.label() + " must be at most " + max + " characters.");
        }
        if (d.pattern() != null && !SafeRegex.matches(d.pattern(), cleaned)) {
            throw new RuleViolation(d.label() + " has an invalid format.");
        }
        return cleaned;
    }

    private static Object number(FieldDefinition d, Object v) {
        BigDecimal n;
        if (v instanceof BigDecimal bd) {
            n = bd;
        } else if (v instanceof BigInteger bi) {
            if (bi.bitLength() > 100) {
                throw new RuleViolation(d.label() + " is out of range.");
            }
            n = new BigDecimal(bi);
        } else if (v instanceof Double || v instanceof Float) {
            double x = ((Number) v).doubleValue();
            if (Double.isNaN(x) || Double.isInfinite(x)) {
                throw new RuleViolation(d.label() + " must be a number.");
            }
            n = BigDecimal.valueOf(x);
        } else if (v instanceof Integer || v instanceof Long || v instanceof Short || v instanceof Byte) {
            n = BigDecimal.valueOf(((Number) v).longValue());
        } else {
            throw new RuleViolation(d.label() + " must be a number.");
        }
        // Check shape BEFORE any arithmetic: 1E+999999999 is a valid BigDecimal that is costly to expand.
        if (n.scale() > 20 || n.scale() < -20 || n.precision() > 30) {
            throw new RuleViolation(d.label() + " is out of range.");
        }
        n = n.stripTrailingZeros();
        if (n.scale() < 0) {
            n = n.setScale(0);
        }
        if (n.abs().compareTo(HARD_MAX_NUMBER) > 0) {
            throw new RuleViolation(d.label() + " is out of range.");
        }
        if (d.minValue() != null && n.compareTo(d.minValue()) < 0) {
            throw new RuleViolation(d.label() + " must be at least " + plain(d.minValue()) + ".");
        }
        if (d.maxValue() != null && n.compareTo(d.maxValue()) > 0) {
            throw new RuleViolation(d.label() + " must be at most " + plain(d.maxValue()) + ".");
        }
        if (n.scale() == 0 && n.precision() <= 18) {
            return n.longValueExact();
        }
        return n;
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static Object date(FieldDefinition d, Object v) {
        String message = d.label() + " must be a date in the format YYYY-MM-DD.";
        if (!(v instanceof String s)) {
            throw new RuleViolation(message);
        }
        String t = s.strip();
        if (t.isEmpty()) {
            return null;
        }
        if (t.length() != 10) { // also rules out signed / expanded years
            throw new RuleViolation(message);
        }
        LocalDate date;
        try {
            date = LocalDate.parse(t);
        } catch (DateTimeParseException e) {
            throw new RuleViolation(message);
        }
        if (date.isBefore(MIN_DATE) || date.isAfter(MAX_DATE)) {
            throw new RuleViolation(d.label() + " is outside the supported date range.");
        }
        return date.toString();
    }

    private static Object bool(FieldDefinition d, Object v) {
        if (v instanceof Boolean b) {
            return b;
        }
        throw new RuleViolation(d.label() + " must be true or false.");
    }

    private static Object select(FieldDefinition d, Object v) {
        if (!(v instanceof String s)) {
            throw new RuleViolation(d.label() + " must be one of the allowed options.");
        }
        String t = s.strip();
        if (t.isEmpty()) {
            return null;
        }
        if (!d.options().contains(t)) {
            throw new RuleViolation(d.label() + " must be one of the allowed options.");
        }
        return t;
    }

    private static Object multiSelect(FieldDefinition d, Object v) {
        if (!(v instanceof List<?> list)) {
            throw new RuleViolation(d.label() + " must be a list of the allowed options.");
        }
        if (list.isEmpty()) {
            return null;
        }
        if (list.size() > Math.min(d.options().size(), MAX_OPTIONS)) {
            throw new RuleViolation(d.label() + " has too many selections.");
        }
        Set<String> chosen = new LinkedHashSet<>();
        for (Object item : list) {
            if (!(item instanceof String s) || !d.options().contains(s.strip())) {
                throw new RuleViolation(d.label() + " contains a value that is not an allowed option.");
            }
            if (!chosen.add(s.strip())) {
                throw new RuleViolation(d.label() + " contains duplicate selections.");
            }
        }
        return new ArrayList<>(chosen);
    }

    private static Object email(FieldDefinition d, Object v) {
        if (!(v instanceof String s)) {
            throw new RuleViolation(d.label() + " must be an email address.");
        }
        String cleaned = TextSanitizer.clean(s, false, HARD_EMAIL_MAX, d.label());
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.length() > HARD_EMAIL_MAX || cleaned.contains("..") || !EMAIL.matcher(cleaned).matches()) {
            throw new RuleViolation(d.label() + " must be a valid email address.");
        }
        return cleaned.toLowerCase(Locale.ROOT);
    }

    private static Object phone(FieldDefinition d, Object v) {
        if (!(v instanceof String s)) {
            throw new RuleViolation(d.label() + " must be a phone number.");
        }
        String cleaned = TextSanitizer.clean(s, false, HARD_PHONE_MAX, d.label());
        if (cleaned.isEmpty()) {
            return null;
        }
        if (!PHONE.matcher(cleaned).matches()) {
            throw new RuleViolation(d.label() + " must be a valid phone number.");
        }
        return cleaned;
    }

    private static Object url(FieldDefinition d, Object v) {
        String message = d.label() + " must be a valid http or https URL.";
        if (!(v instanceof String s)) {
            throw new RuleViolation(message);
        }
        String cleaned = TextSanitizer.clean(s, false, HARD_URL_MAX, d.label());
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.length() > HARD_URL_MAX) {
            throw new RuleViolation(message);
        }
        try {
            URI uri = new URI(cleaned);
            String scheme = uri.getScheme();
            boolean httpScheme = scheme != null
                    && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
            if (!httpScheme || uri.getHost() == null || uri.getHost().isEmpty() || uri.getUserInfo() != null) {
                throw new RuleViolation(message);
            }
        } catch (URISyntaxException e) {
            throw new RuleViolation(message);
        }
        return cleaned;
    }

    // ------------------------------------------------------------------ spreadsheet text -> raw value

    private static Object fromText(FieldDefinition d, String t) {
        switch (d.type()) {
            case NUMBER:
                if (t.length() > 40) {
                    throw new RuleViolation(d.label() + " must be a number.");
                }
                try {
                    return new BigDecimal(t.replace(",", ""));
                } catch (NumberFormatException e) {
                    throw new RuleViolation(d.label() + " must be a number.");
                }
            case BOOLEAN: {
                String x = t.toLowerCase(Locale.ROOT);
                if (x.equals("yes") || x.equals("y") || x.equals("true") || x.equals("1")) {
                    return Boolean.TRUE;
                }
                if (x.equals("no") || x.equals("n") || x.equals("false") || x.equals("0")) {
                    return Boolean.FALSE;
                }
                throw new RuleViolation(d.label() + " must be Yes or No.");
            }
            case MULTI_SELECT: {
                List<String> out = new ArrayList<>();
                for (String part : t.split(";", -1)) {
                    String p = part.strip();
                    if (!p.isEmpty()) {
                        out.add(p);
                    }
                }
                if (out.size() > MAX_OPTIONS) {
                    throw new RuleViolation(d.label() + " has too many selections.");
                }
                return out;
            }
            case DATE: {
                String message = d.label() + " must be a date (DD/MM/YYYY or YYYY-MM-DD).";
                if (t.length() > 10) {
                    throw new RuleViolation(message);
                }
                try {
                    if (t.contains("/")) {
                        return LocalDate.parse(t, DMY).toString();
                    }
                    return LocalDate.parse(t).toString();
                } catch (DateTimeParseException e) {
                    throw new RuleViolation(message);
                }
            }
            default:
                return t;
        }
    }

    /** Which field types accept free-text rules (length and pattern). */
    static boolean isTextual(FieldType type) {
        return type == FieldType.TEXT || type == FieldType.TEXTAREA;
    }
}
