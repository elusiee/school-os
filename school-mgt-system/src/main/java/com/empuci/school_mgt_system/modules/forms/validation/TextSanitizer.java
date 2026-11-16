package com.empuci.school_mgt_system.modules.forms.validation;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Turns untrusted text into safe plain text, or rejects it.
 *
 * <p>What it does: Unicode NFC normalization; removal of control characters, lone surrogates,
 * bidirectional-override characters (used for "Trojan Source" spoofing) and zero-width characters;
 * trimming; and rejection of anything that looks like HTML or a script URL. Rejecting (instead of
 * silently rewriting) means the caller always gets back exactly what was validated.
 */
final class TextSanitizer {

    /** "&lt;" followed by a letter, "/", "!" or "?" starts a tag, comment or processing instruction. */
    private static final Pattern MARKUP = Pattern.compile("<[/!?a-zA-Z]");

    /** Script-capable URL schemes at the very start of a value (so "Data: 5" is still fine). */
    private static final Pattern DANGEROUS_SCHEME = Pattern.compile(
            "^(?:(?:javascript|vbscript)\\s*:|data\\s*:\\s*(?:text|application|image)/)",
            Pattern.CASE_INSENSITIVE);

    private TextSanitizer() {
    }

    /**
     * @param multiline         when true, line feeds are kept; otherwise tabs and line feeds become spaces
     * @param hardMaxCodePoints absolute ceiling checked before any expensive work
     * @param label             human label used in error messages
     * @return the cleaned text, possibly empty (callers treat empty as "not provided")
     * @throws RuleViolation if the text is too long or contains markup
     */
    static String clean(String input, boolean multiline, int hardMaxCodePoints, String label) {
        // A string longer than 4x the ceiling is over the ceiling in code points too, whatever it
        // contains. Checking first keeps normalization from running over a huge attacker string.
        if (input.length() > hardMaxCodePoints * 4) {
            throw new RuleViolation(label + " is too long.");
        }
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder(normalized.length());
        int i = 0;
        while (i < normalized.length()) {
            int cp = normalized.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '\r') {
                continue;
            }
            if (cp == '\n') {
                sb.append(multiline ? '\n' : ' ');
                continue;
            }
            if (cp == '\t') {
                sb.append(' ');
                continue;
            }
            if (Character.isISOControl(cp)) {
                continue;
            }
            if (cp >= 0xD800 && cp <= 0xDFFF) {
                continue; // unpaired surrogate
            }
            if ((cp >= 0x202A && cp <= 0x202E) || (cp >= 0x2066 && cp <= 0x2069)
                    || cp == 0x200B || cp == 0xFEFF || cp == 0x2060) {
                continue;
            }
            sb.appendCodePoint(cp);
        }
        String result = sb.toString().strip();
        if (MARKUP.matcher(result).find()) {
            throw new RuleViolation(label + " must not contain HTML or script markup.");
        }
        if (DANGEROUS_SCHEME.matcher(result).find()) {
            throw new RuleViolation(label + " must not start with a script or data URL.");
        }
        return result;
    }
}
