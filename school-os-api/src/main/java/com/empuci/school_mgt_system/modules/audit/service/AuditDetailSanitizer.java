package com.empuci.school_mgt_system.modules.audit.service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Strips control characters and redacts sensitive key=value fields before audit details
 * are written to {@code audit_logs.details} (ADR-07).
 */
public final class AuditDetailSanitizer {

    private static final int MAX_DETAILS_LENGTH = 4000;

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "narrative",
            "welfarenote",
            "safeguardingnote",
            "allergy",
            "allergies",
            "dietarynote",
            "medicalnote",
            "licensenumber",
            "licencenumber",
            "idnumber",
            "nationalid",
            "passportnumber",
            "token",
            "qrtoken",
            "secret",
            "password",
            "authorization",
            "apikey",
            "devicetoken"
    );

    private static final Pattern KV_PATTERN = Pattern.compile("([A-Za-z0-9_.-]+)\\s*([=:])\\s*([^;\\r\\n]+)");

    private AuditDetailSanitizer() {}

    public static String sanitize(String raw) {
        if (raw == null || raw.isBlank()) {
            return raw;
        }
        String cleaned = raw.replaceAll("[\\p{Cntrl}&&[^\\t ]]", " ").trim();
        Matcher matcher = KV_PATTERN.matcher(cleaned);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String sep = matcher.group(2);
            String val = matcher.group(3);
            String normalizedKey = key.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
            String replacement = SENSITIVE_KEYS.contains(normalizedKey)
                    ? key + sep + "[REDACTED]"
                    : key + sep + val;
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        String result = out.toString();
        return result.length() > MAX_DETAILS_LENGTH ? result.substring(0, MAX_DETAILS_LENGTH) : result;
    }
}
