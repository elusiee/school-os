package com.empuci.school_mgt_system.modules.forms.validation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Runs school-defined regular expressions without letting them hurt the server.
 *
 * <p>A school administrator chooses these patterns and strangers supply the text they are matched
 * against, so a pattern such as {@code (a+)+$} could freeze a request thread (ReDoS). Three layers:
 * patterns are length-capped and screened when they are defined; they are probed against hostile
 * input at definition time; and every match at runtime runs under a hard time budget.
 */
final class SafeRegex {

    static final int MAX_PATTERN_LENGTH = 200;
    private static final long MATCH_BUDGET_NANOS = 100_000_000L; // 100 ms
    private static final long PROBE_BUDGET_NANOS = 100_000_000L;
    private static final int PROBE_LENGTH = 300;

    /** A group that contains a quantifier and is itself quantified, e.g. (a+)+ or (a*)*. */
    private static final Pattern NESTED_QUANTIFIER = Pattern.compile("\\([^()]*[*+}][^()]*\\)\\s*[*+{]");
    /** Back-references and look-behind make matching cost hard to bound. */
    private static final Pattern UNSUPPORTED = Pattern.compile("\\\\[1-9]|\\\\k<|\\(\\?<[=!]");
    /** Repeated unbounded wildcards such as .*.* */
    private static final Pattern REPEATED_WILDCARD = Pattern.compile("(?:\\.[*+]\\s*){2,}");

    private SafeRegex() {
    }

    /** Rejects a pattern that is too long, malformed, risky in shape, or slow on probe input. */
    static void assertSafeDefinition(String regex) {
        if (regex == null || regex.isBlank()) {
            throw new RuleViolation("Pattern must not be blank.");
        }
        if (regex.length() > MAX_PATTERN_LENGTH) {
            throw new RuleViolation("Pattern is too long (maximum " + MAX_PATTERN_LENGTH + " characters).");
        }
        final Pattern compiled;
        try {
            compiled = Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            throw new RuleViolation("Pattern is not a valid regular expression.");
        }
        if (NESTED_QUANTIFIER.matcher(regex).find() || UNSUPPORTED.matcher(regex).find()
                || REPEATED_WILDCARD.matcher(regex).find()) {
            throw new RuleViolation("Pattern uses a construct that is not allowed "
                    + "(nested repetition, back-reference or look-behind).");
        }
        // Probe length is deliberately modest: catastrophic patterns blow up at a few dozen
        // characters, while long probes would wrongly reject harmless patterns such as (a|b)+.
        List<String> probes = new ArrayList<>(List.of(
                "a".repeat(PROBE_LENGTH) + "!",
                "ab".repeat(PROBE_LENGTH / 2) + "!",
                "0".repeat(PROBE_LENGTH) + "x",
                " ".repeat(PROBE_LENGTH) + "x",
                "a1".repeat(PROBE_LENGTH / 2) + "-"));
        // Also stress the pattern with input built from the characters it actually mentions.
        Set<Character> literals = new LinkedHashSet<>();
        for (char ch : regex.toCharArray()) {
            if (Character.isLetterOrDigit(ch)) {
                literals.add(ch);
                if (literals.size() >= 8) {
                    break;
                }
            }
        }
        for (char ch : literals) {
            probes.add(String.valueOf(ch).repeat(PROBE_LENGTH) + "!");
        }
        for (String probe : probes) {
            try {
                compiled.matcher(new DeadlineSequence(probe, System.nanoTime() + PROBE_BUDGET_NANOS)).matches();
            } catch (MatchTimeout | StackOverflowError e) {
                // StackOverflowError: java.util.regex recurses per repetition and can exhaust the
                // stack on hostile input before any timer fires. It is recoverable here.
                throw new RuleViolation("Pattern is too slow to evaluate safely. Simplify it.");
            }
        }
    }

    /** Full-match test (like Bean Validation's @Pattern) under a time budget. */
    static boolean matches(String regex, String input) {
        final Pattern compiled;
        try {
            compiled = Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            throw new RuleViolation("Value could not be checked against its format rule.");
        }
        try {
            return compiled.matcher(new DeadlineSequence(input, System.nanoTime() + MATCH_BUDGET_NANOS)).matches();
        } catch (MatchTimeout | StackOverflowError e) {
            throw new RuleViolation("Value could not be checked against its format rule.");
        }
    }

    private static final class MatchTimeout extends RuntimeException {
        MatchTimeout() {
            super("regex budget exceeded", null, false, false);
        }
    }

    /** CharSequence that aborts the match once the deadline has passed. */
    private static final class DeadlineSequence implements CharSequence {
        private final CharSequence base;
        private final long deadlineNanos;
        private int ticks;

        DeadlineSequence(CharSequence base, long deadlineNanos) {
            this.base = base;
            this.deadlineNanos = deadlineNanos;
        }

        @Override
        public int length() {
            return base.length();
        }

        @Override
        public char charAt(int index) {
            if ((++ticks & 0x3FF) == 0 && System.nanoTime() > deadlineNanos) {
                throw new MatchTimeout();
            }
            return base.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new DeadlineSequence(base.subSequence(start, end), deadlineNanos);
        }

        @Override
        public String toString() {
            return base.toString();
        }
    }
}
