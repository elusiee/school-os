package com.empuci.school_mgt_system.modules.legal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fills {{placeholders}} in a legal text. A placeholder is resolved only when the setting exists AND has a
 * value (an empty string counts as a deliberate value); everything else stays visible and is reported, so a
 * document with an unfilled placeholder can never be published.
 */
public final class PlaceholderRenderer {

    private static final Pattern TOKEN = Pattern.compile("\\{\\{\\s*([a-z][a-z0-9_]*)\\s*}}");

    private PlaceholderRenderer() {
    }

    public record Result(String text, Set<String> unresolved) {}

    public static Result render(String content, Map<String, String> values) {
        Set<String> unresolved = new TreeSet<>();
        Matcher m = TOKEN.matcher(content == null ? "" : content);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String value = values.get(key);
            if (value == null) {
                unresolved.add(key);
                m.appendReplacement(out, Matcher.quoteReplacement(m.group()));
            } else {
                m.appendReplacement(out, Matcher.quoteReplacement(value));
            }
        }
        m.appendTail(out);
        return new Result(out.toString(), unresolved);
    }

    public static Set<String> tokensIn(String content) {
        Set<String> keys = new TreeSet<>();
        Matcher m = TOKEN.matcher(content == null ? "" : content);
        while (m.find()) keys.add(m.group(1));
        return keys;
    }

    public static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
