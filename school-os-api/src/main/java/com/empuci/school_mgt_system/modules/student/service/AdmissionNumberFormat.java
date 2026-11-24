package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Single place that renders and validates admission-number formats.
 * <p>
 * Existing stored formats keep working: rendering still falls back to the default
 * format when {@code {SEQ}} is missing and leaves unknown tokens untouched.
 * Strict token/length rules are applied when settings are saved.
 */
@Component
public class AdmissionNumberFormat {

    public static final int MAX_LENGTH = 100;
    public static final int BRANCH_CODE_MAX_LENGTH = 20;
    public static final String DEFAULT_FORMAT = "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}";
    public static final String BRANCH_TOKEN = "{BRANCH}";

    public static final Pattern BRANCH_CODE_PATTERN =
            Pattern.compile("^(?=.*[A-Z0-9])[A-Z0-9-]{1," + BRANCH_CODE_MAX_LENGTH + "}$");

    public static final String BRANCH_CODE_RULE_MESSAGE =
            "Branch code may contain only letters, digits and hyphens, and must be 1-20 characters.";

    private static final Set<String> SUPPORTED_TOKENS =
            Set.of("PREFIX", "SEPARATOR", "YEAR", "BRANCH", "SEQ");

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\{([^{}]*)}");

    public boolean usesBranch(AdmissionConfig config) {
        return effectiveFormat(config).contains(BRANCH_TOKEN);
    }

    public String effectiveFormat(AdmissionConfig config) {
        String format = config.getFormat();
        // A format without {SEQ} would produce the same number forever, so fall back to the default.
        return format != null && format.contains("{SEQ}") ? format : DEFAULT_FORMAT;
    }

    public String render(AdmissionConfig config, int year, String branchCode) {
        int padding = Math.max(1, config.getPaddingLength());
        if (padding > MAX_LENGTH) {
            throw new IllegalStateException(
                    "The admission sequence padding length is " + padding
                            + ", but the maximum is " + MAX_LENGTH + ".");
        }
        // Use the new helper method that handles both GLOBAL and BRANCH scope
        int counter = config.getCounter(branchCode);
        String paddedSequence = String.format(
                "%0" + padding + "d",
                counter);
        String branch = branchCode == null ? "" : branchCode;
        return renderWithValues(effectiveFormat(config), config, String.valueOf(year), paddedSequence, branch);
    }

    /**
     * Worst-case render used when settings are saved. It uses the configured
     * prefix/separator, a 4-digit year, a 20-character branch code (the maximum
     * allowed) and the widest sequence the current configuration can ask for.
     */
    public String renderWorstCase(AdmissionConfig config) {
        int padding = Math.max(1, config.getPaddingLength());
        if (padding > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "The admission sequence padding length is " + padding
                            + ", but the maximum is " + MAX_LENGTH + ".");
        }
        // For worst case, we need to consider the counter scope
        int counter;
        if (config.getCounterScope() == AdmissionConfig.CounterScope.BRANCH
                && config.getCurrentSequenceCounter() instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Integer> map = (Map<String, Integer>) config.getCurrentSequenceCounter();
            // Find the max counter across all branches for worst case
            counter = map.values().stream().max(Integer::compareTo).orElse(1);
        } else {
            counter = config.getCurrentSequenceCounter() instanceof Integer
                    ? (Integer) config.getCurrentSequenceCounter()
                    : 1;
        }
        int counterDigits = String.valueOf(Math.max(1, counter)).length();
        String sequence = "9".repeat(Math.max(padding, counterDigits));
        String branch = usesBranch(config) ? "X".repeat(BRANCH_CODE_MAX_LENGTH) : "";
        return renderWithValues(effectiveFormat(config), config, "9999", sequence, branch);
    }

    private String renderWithValues(String format,
                                    AdmissionConfig config,
                                    String year,
                                    String sequence,
                                    String branchCode) {
        return format
                .replace("{PREFIX}", Objects.toString(config.getAdmissionNumberPrefix(), ""))
                .replace("{SEPARATOR}", Objects.toString(config.getAdmissionNumberSeparator(), ""))
                .replace("{YEAR}", year)
                .replace("{BRANCH}", branchCode)
                .replace("{SEQ}", sequence);
    }

    public void validateSyntax(AdmissionConfig config) {
        String format = config.getFormat();
        if (format == null || format.isBlank()) {
            throw new IllegalArgumentException("The admission number format is required.");
        }

        Matcher matcher = TOKEN_PATTERN.matcher(format);
        while (matcher.find()) {
            String token = matcher.group(1);
            if (!SUPPORTED_TOKENS.contains(token)) {
                throw new IllegalArgumentException(
                        "Unsupported admission number token {" + token + "}. "
                                + "Supported tokens are {PREFIX}, {SEPARATOR}, {YEAR}, {BRANCH} and {SEQ}.");
            }
        }

        String withoutTokens = TOKEN_PATTERN.matcher(format).replaceAll("");
        if (withoutTokens.indexOf('{') >= 0 || withoutTokens.indexOf('}') >= 0) {
            throw new IllegalArgumentException("The admission number format contains an unmatched brace.");
        }

        if (!format.contains("{SEQ}")) {
            throw new IllegalArgumentException("The admission number format must include {SEQ}.");
        }
        // Note: No validation tying format to counter scope. {BRANCH} is just formatting.
    }

    public void validateMaximumLength(AdmissionConfig config) {
        String worstCase = renderWorstCase(config);
        if (worstCase.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "This admission format can produce a number of " + worstCase.length()
                            + " characters, but the maximum is " + MAX_LENGTH
                            + ". Shorten the format, prefix, separator, year or sequence padding.");
        }
    }

    public void assertGeneratedLength(String admissionNumber) {
        if (admissionNumber.length() > MAX_LENGTH) {
            throw new IllegalStateException(
                    "The generated admission number is " + admissionNumber.length()
                            + " characters long, but the maximum is " + MAX_LENGTH
                            + ". Shorten the admission format, prefix, separator, padding length or branch code.");
        }
    }

    public static boolean isValidBranchCode(String code) {
        return code != null && BRANCH_CODE_PATTERN.matcher(code).matches();
    }

    public static String normalizeBranchCode(String raw) {
        if (raw == null) return null;
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }
}