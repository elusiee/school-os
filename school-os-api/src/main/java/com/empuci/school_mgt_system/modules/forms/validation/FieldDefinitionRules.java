package com.empuci.school_mgt_system.modules.forms.validation;

import com.empuci.school_mgt_system.modules.forms.enums.FieldType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rules for what a school administrator is allowed to put INTO a field definition. Labels and
 * options are shown to other people, so they get the same sanitizing as user input, and patterns are
 * screened for ReDoS before they can ever be stored.
 */
public final class FieldDefinitionRules {

    public static final int MAX_LABEL_LENGTH = 200;
    public static final int MAX_HELP_TEXT_LENGTH = 500;
    private static final BigDecimal LIMIT_BOUND = new BigDecimal("1000000000000000");

    /** The cleaned, consistent configuration that is safe to persist. */
    public record Normalized(String label, String helpText, Integer minLength, Integer maxLength,
                             BigDecimal minValue, BigDecimal maxValue, String pattern, List<String> options) {
    }

    private FieldDefinitionRules() {
    }

    /** @throws CustomFieldValidationException if the key is not a valid field key */
    public static String requireValidKey(String key) {
        if (key == null || key.length() > 64 || !DynamicFieldValidator.KEY_PATTERN.matcher(key).matches()) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put("fieldKey", "Field key must start with a lowercase letter and contain only "
                    + "lowercase letters, digits and underscores (maximum 64 characters).");
            throw new CustomFieldValidationException(errors);
        }
        return key;
    }

    public static Normalized normalize(FieldType type, String label, String helpText,
                                       Integer minLength, Integer maxLength,
                                       BigDecimal minValue, BigDecimal maxValue,
                                       String pattern, List<String> options) {
        Map<String, String> errors = new LinkedHashMap<>();

        String cleanLabel = null;
        try {
            cleanLabel = TextSanitizer.clean(label == null ? "" : label, false, MAX_LABEL_LENGTH, "Label");
            if (cleanLabel.isEmpty()) {
                errors.put("label", "Label is required.");
            } else if (cleanLabel.codePointCount(0, cleanLabel.length()) > MAX_LABEL_LENGTH) {
                errors.put("label", "Label must be at most " + MAX_LABEL_LENGTH + " characters.");
            }
        } catch (RuleViolation e) {
            errors.put("label", e.getMessage());
        }

        String cleanHelp = null;
        if (helpText != null) {
            try {
                cleanHelp = TextSanitizer.clean(helpText, false, MAX_HELP_TEXT_LENGTH, "Help text");
                if (cleanHelp.isEmpty()) {
                    cleanHelp = null;
                } else if (cleanHelp.codePointCount(0, cleanHelp.length()) > MAX_HELP_TEXT_LENGTH) {
                    errors.put("helpText", "Help text must be at most " + MAX_HELP_TEXT_LENGTH + " characters.");
                }
            } catch (RuleViolation e) {
                errors.put("helpText", e.getMessage());
            }
        }

        boolean textual = DynamicFieldValidator.isTextual(type);
        int hard = type == FieldType.TEXTAREA ? DynamicFieldValidator.HARD_TEXTAREA_MAX
                : DynamicFieldValidator.HARD_TEXT_MAX;
        if (textual) {
            if (minLength != null && (minLength < 0 || minLength > hard)) {
                errors.put("minLength", "Minimum length must be between 0 and " + hard + ".");
            }
            if (maxLength != null && (maxLength < 1 || maxLength > hard)) {
                errors.put("maxLength", "Maximum length must be between 1 and " + hard + ".");
            }
            if (minLength != null && maxLength != null && minLength > maxLength
                    && !errors.containsKey("minLength") && !errors.containsKey("maxLength")) {
                errors.put("minLength", "Minimum length cannot exceed maximum length.");
            }
        } else {
            if (minLength != null) {
                errors.put("minLength", "Length limits only apply to text fields.");
            }
            if (maxLength != null) {
                errors.put("maxLength", "Length limits only apply to text fields.");
            }
        }

        if (type == FieldType.NUMBER) {
            checkLimit("minValue", minValue, errors);
            checkLimit("maxValue", maxValue, errors);
            if (minValue != null && maxValue != null && !errors.containsKey("minValue")
                    && !errors.containsKey("maxValue") && minValue.compareTo(maxValue) > 0) {
                errors.put("minValue", "Minimum value cannot exceed maximum value.");
            }
        } else {
            if (minValue != null) {
                errors.put("minValue", "Value limits only apply to number fields.");
            }
            if (maxValue != null) {
                errors.put("maxValue", "Value limits only apply to number fields.");
            }
        }

        String cleanPattern = null;
        if (pattern != null && !pattern.isBlank()) {
            if (!textual) {
                errors.put("pattern", "Patterns only apply to text fields.");
            } else {
                try {
                    SafeRegex.assertSafeDefinition(pattern);
                    cleanPattern = pattern;
                } catch (RuleViolation e) {
                    errors.put("pattern", e.getMessage());
                }
            }
        }

        List<String> cleanOptions = null;
        boolean choice = type == FieldType.SELECT || type == FieldType.MULTI_SELECT;
        if (choice) {
            if (options == null || options.isEmpty()) {
                errors.put("options", "At least one option is required.");
            } else if (options.size() > DynamicFieldValidator.MAX_OPTIONS) {
                errors.put("options", "At most " + DynamicFieldValidator.MAX_OPTIONS + " options are allowed.");
            } else {
                cleanOptions = new ArrayList<>();
                Set<String> seen = new LinkedHashSet<>();
                for (String option : options) {
                    try {
                        String c = TextSanitizer.clean(option == null ? "" : option, false,
                                DynamicFieldValidator.MAX_OPTION_LENGTH, "Option");
                        if (c.isEmpty()) {
                            errors.put("options", "Options must not be blank.");
                            break;
                        }
                        if (c.codePointCount(0, c.length()) > DynamicFieldValidator.MAX_OPTION_LENGTH) {
                            errors.put("options", "Each option must be at most "
                                    + DynamicFieldValidator.MAX_OPTION_LENGTH + " characters.");
                            break;
                        }
                        if (!seen.add(c)) {
                            errors.put("options", "Options must be unique.");
                            break;
                        }
                        cleanOptions.add(c);
                    } catch (RuleViolation e) {
                        errors.put("options", e.getMessage());
                        break;
                    }
                }
            }
        } else if (options != null && !options.isEmpty()) {
            errors.put("options", "Options only apply to select fields.");
        }

        if (!errors.isEmpty()) {
            throw new CustomFieldValidationException(errors);
        }
        return new Normalized(cleanLabel, cleanHelp, textual ? minLength : null, textual ? maxLength : null,
                type == FieldType.NUMBER ? minValue : null, type == FieldType.NUMBER ? maxValue : null,
                cleanPattern, cleanOptions);
    }

    /**
     * Cleans administrator-supplied plain text such as a form title or description.
     *
     * @return the cleaned text, or null when it is blank
     * @throws CustomFieldValidationException (keyed by {@code property}) on markup or excess length
     */
    public static String cleanPlainText(String input, boolean multiline, int max, String property, String label) {
        if (input == null) {
            return null;
        }
        try {
            String cleaned = TextSanitizer.clean(input, multiline, max, label);
            if (cleaned.codePointCount(0, cleaned.length()) > max) {
                throw new RuleViolation(label + " must be at most " + max + " characters.");
            }
            return cleaned.isEmpty() ? null : cleaned;
        } catch (RuleViolation e) {
            Map<String, String> errors = new LinkedHashMap<>();
            errors.put(property, e.getMessage());
            throw new CustomFieldValidationException(errors);
        }
    }

    private static void checkLimit(String property, BigDecimal value, Map<String, String> errors) {
        if (value == null) {
            return;
        }
        if (value.scale() > 6 || value.scale() < -20 || value.precision() > 30
                || value.abs().compareTo(LIMIT_BOUND) > 0) {
            errors.put(property, "Value is out of range.");
        }
    }
}
