
package com.empuci.school_mgt_system.common.notification;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TemplateVariableRenderer {

    private static final Pattern PLACEHOLDER =
            Pattern.compile("\\{\\{\\s*([a-zA-Z][a-zA-Z0-9_]*)\\s*}}");

    public String renderText(
            String template,
            Map<String, ?> variables
    ) {
        return render(template, variables, false);
    }

    public String renderHtml(
            String template,
            Map<String, ?> variables
    ) {
        return render(template, variables, true);
    }

    private String render(
            String template,
            Map<String, ?> variables,
            boolean escapeHtml
    ) {
        if (template == null || template.isEmpty()) {
            return template;
        }

        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String variableName = matcher.group(1);

            if (!variables.containsKey(variableName)) {
                throw new IllegalArgumentException(
                        "Unknown template variable: " + variableName
                );
            }

            Object value = variables.get(variableName);
            String replacement = value == null ? "" : value.toString();

            if (escapeHtml) {
                replacement = escapeHtml(replacement);
            }

            matcher.appendReplacement(
                    result,
                    Matcher.quoteReplacement(replacement)
            );
        }

        matcher.appendTail(result);
        return result.toString();
    }

    private String escapeHtml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    public Map<String, Object> buildSystemVariables(
            String schoolName,
            String schoolAddress,
            String branchName,
            String senderName
    ) {
        return Map.of(
                "school_name", schoolName == null ? "" : schoolName,
                "school_address", schoolAddress == null ? "" : schoolAddress,
                "branch_name", branchName == null ? "" : branchName,
                "sender_name", senderName == null ? "" : senderName,
                "current_date", java.time.LocalDate.now().toString()
        );
    }

    public Map<String, Object> mergeVariables(
            Map<String, Object> systemVariables,
            Map<String, Object> customVariables
    ) {
        Map<String, Object> merged = new java.util.HashMap<>();

        if (customVariables != null) {
            merged.putAll(customVariables);
        }

        // Application-controlled values override user-supplied values.
        merged.putAll(systemVariables);

        return Collections.unmodifiableMap(merged);
    }
}
