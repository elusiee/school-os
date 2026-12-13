package com.empuci.school_mgt_system.modules.admin.service.websitecms.blocks;

import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Strict validator for cms-richtext-v1 structured JSON.
 * Rejects unknown nodes/marks/attrs, raw HTML, scripts/styles, JS URLs, and oversize payloads.
 * Rich text is a shared CMS block-registry format (not a separate page-content system).
 */
public final class RichTextValidator {

    public static final String FORMAT = "cms-richtext-v1";
    public static final int VERSION = 1;
    public static final int MAX_DOC_NODES = 500;
    public static final int MAX_TEXT_LENGTH = 20000;
    public static final int MAX_NODE_DEPTH = 8;

    private static final Set<String> ROOT_FIELDS = Set.of("format", "version", "doc");
    private static final Set<String> BLOCK_TYPES = Set.of("paragraph", "heading", "blockquote", "ordered_list", "bullet_list");
    private static final Set<String> PARAGRAPH_FIELDS = Set.of("type", "children");
    private static final Set<String> HEADING_FIELDS = Set.of("type", "level", "children");
    private static final Set<String> BLOCKQUOTE_FIELDS = Set.of("type", "children");
    private static final Set<String> LIST_FIELDS = Set.of("type", "items");
    private static final Set<String> LIST_ITEM_FIELDS = Set.of("type", "children");
    private static final Set<String> TEXT_FIELDS = Set.of("text", "marks");
    private static final Set<String> LINK_FIELDS = Set.of("type", "href", "children");
    private static final Set<String> ALLOWED_MARKS = Set.of("bold", "italic", "underline", "inline_code");
    private static final Set<String> ALLOWED_URL_SCHEMES = Set.of("http", "https", "mailto", "tel");

    private final List<String> errors = new ArrayList<>();
    private int nodeCount = 0;
    private int totalTextLength = 0;

    private RichTextValidator() {}

    public static ValidationResult validate(JsonNode node) {
        RichTextValidator v = new RichTextValidator();
        v.validateRoot(node);
        return new ValidationResult(v.errors.isEmpty(), List.copyOf(v.errors));
    }

    public record ValidationResult(boolean valid, List<String> errors) {
        public String message() {
            return String.join("; ", errors);
        }
    }

    private void validateRoot(JsonNode node) {
        if (node == null || node.isNull()) {
            errors.add("rich_text content is required");
            return;
        }
        if (!node.isObject()) {
            errors.add("rich_text content must be an object");
            return;
        }
        rejectUnknownFields(node, ROOT_FIELDS, "rich_text root");
        requireString(node, "format", "rich_text root");
        if (node.has("format") && node.get("format").isString() && !FORMAT.equals(node.get("format").asString())) {
            errors.add("rich_text root.format must be '" + FORMAT + "'");
        }
        if (!node.has("version") || !node.get("version").isInt() || node.get("version").asInt() != VERSION) {
            errors.add("rich_text root.version must be " + VERSION);
        }
        JsonNode doc = node.get("doc");
        if (doc == null || !doc.isArray()) {
            errors.add("rich_text root.doc must be an array");
            return;
        }
        if (doc.isEmpty()) {
            errors.add("rich_text root.doc must not be empty");
            return;
        }
        for (int i = 0; i < doc.size(); i++) {
            validateBlockNode(doc.get(i), "doc[" + i + "]", 1, true);
        }
    }

    private void validateBlockNode(JsonNode node, String path, int depth, boolean allowHeading) {
        if (!enterNode(path)) return;
        if (node == null || !node.isObject()) {
            errors.add(path + " must be an object");
            return;
        }
        String type = textOrNull(node, "type");
        if (type == null) {
            errors.add(path + ".type is required");
            return;
        }
        switch (type) {
            case "paragraph" -> validateParagraph(node, path, depth);
            case "heading" -> {
                if (!allowHeading) {
                    errors.add(path + " heading is not allowed in this context");
                }
                validateHeading(node, path, depth);
            }
            case "blockquote" -> validateBlockquote(node, path, depth);
            case "ordered_list", "bullet_list" -> validateList(node, path, depth, type);
            default -> errors.add(path + ".type '" + type + "' is not supported");
        }
    }

    private void validateParagraph(JsonNode node, String path, int depth) {
        rejectUnknownFields(node, PARAGRAPH_FIELDS, path);
        validateInlineChildren(node, path, depth);
    }

    private void validateHeading(JsonNode node, String path, int depth) {
        rejectUnknownFields(node, HEADING_FIELDS, path);
        JsonNode level = node.get("level");
        if (level == null || !level.isInt() || level.asInt() < 2 || level.asInt() > 4) {
            errors.add(path + ".level must be an integer between 2 and 4 (h2-h4; article/page title is h1)");
        }
        validateInlineChildren(node, path, depth);
    }

    private void validateBlockquote(JsonNode node, String path, int depth) {
        rejectUnknownFields(node, BLOCKQUOTE_FIELDS, path);
        JsonNode children = node.get("children");
        if (children == null || !children.isArray() || children.isEmpty()) {
            errors.add(path + ".children must be a non-empty array");
            return;
        }
        if (depth >= MAX_NODE_DEPTH) {
            errors.add(path + " exceeds maximum nesting depth");
            return;
        }
        for (int i = 0; i < children.size(); i++) {
            JsonNode child = children.get(i);
            String childPath = path + ".children[" + i + "]";
            String childType = child != null && child.isObject() ? textOrNull(child, "type") : null;
            if ("heading".equals(childType) || "paragraph".equals(childType)) {
                validateBlockNode(child, childPath, depth + 1, true);
            } else if ("ordered_list".equals(childType) || "bullet_list".equals(childType)) {
                validateBlockNode(child, childPath, depth + 1, false);
            } else {
                errors.add(childPath + " must be paragraph, heading, ordered_list, or bullet_list");
            }
        }
    }

    private void validateList(JsonNode node, String path, int depth, String type) {
        rejectUnknownFields(node, LIST_FIELDS, path);
        JsonNode items = node.get("items");
        if (items == null || !items.isArray() || items.isEmpty()) {
            errors.add(path + ".items must be a non-empty array");
            return;
        }
        if (depth >= MAX_NODE_DEPTH) {
            errors.add(path + " exceeds maximum nesting depth");
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            validateListItem(items.get(i), path + ".items[" + i + "]", depth + 1);
        }
    }

    private void validateListItem(JsonNode node, String path, int depth) {
        if (!enterNode(path)) return;
        if (node == null || !node.isObject()) {
            errors.add(path + " must be an object");
            return;
        }
        String type = textOrNull(node, "type");
        if (!"list_item".equals(type)) {
            errors.add(path + ".type must be 'list_item'");
        }
        rejectUnknownFields(node, LIST_ITEM_FIELDS, path);
        // list items contain inline children (simple, safe)
        validateInlineChildren(node, path, depth);
    }

    private void validateInlineChildren(JsonNode node, String path, int depth) {
        JsonNode children = node.get("children");
        if (children == null || !children.isArray() || children.isEmpty()) {
            errors.add(path + ".children must be a non-empty array");
            return;
        }
        if (depth >= MAX_NODE_DEPTH) {
            errors.add(path + " exceeds maximum nesting depth");
            return;
        }
        for (int i = 0; i < children.size(); i++) {
            validateInlineNode(children.get(i), path + ".children[" + i + "]", depth + 1);
        }
    }

    private void validateInlineNode(JsonNode node, String path, int depth) {
        if (!enterNode(path)) return;
        if (node == null || !node.isObject()) {
            errors.add(path + " must be an object");
            return;
        }
        if (node.has("type")) {
            String type = textOrNull(node, "type");
            if ("link".equals(type)) {
                validateLink(node, path, depth);
            } else {
                errors.add(path + ".type '" + type + "' is not supported for inline nodes");
            }
            return;
        }
        // text node
        rejectUnknownFields(node, TEXT_FIELDS, path);
        if (!node.has("text") || !node.get("text").isString()) {
            errors.add(path + ".text is required and must be a string");
            return;
        }
        String text = node.get("text").asString();
        totalTextLength += text.length();
        if (totalTextLength > MAX_TEXT_LENGTH) {
            errors.add("rich_text content exceeds maximum text length of " + MAX_TEXT_LENGTH);
        }
        if (containsUnsafeMarkup(text)) {
            errors.add(path + ".text contains disallowed markup");
        }
        validateMarks(node.get("marks"), path);
    }

    private void validateLink(JsonNode node, String path, int depth) {
        rejectUnknownFields(node, LINK_FIELDS, path);
        String href = textOrNull(node, "href");
        if (href == null || href.isBlank()) {
            errors.add(path + ".href is required");
        } else if (!isAllowedHref(href)) {
            errors.add(path + ".href has an unsupported or unsafe URL");
        }
        JsonNode children = node.get("children");
        if (children == null || !children.isArray() || children.isEmpty()) {
            errors.add(path + ".children must be a non-empty array");
            return;
        }
        if (depth >= MAX_NODE_DEPTH) {
            errors.add(path + " exceeds maximum nesting depth");
            return;
        }
        for (int i = 0; i < children.size(); i++) {
            JsonNode child = children.get(i);
            String childPath = path + ".children[" + i + "]";
            if (child != null && child.isObject() && child.has("type")) {
                errors.add(childPath + " nested links/typed inline nodes are not allowed inside links");
                continue;
            }
            validateInlineNode(child, childPath, depth + 1);
        }
    }

    private void validateMarks(JsonNode marks, String path) {
        if (marks == null || marks.isNull()) return; // marks optional
        if (!marks.isArray()) {
            errors.add(path + ".marks must be an array");
            return;
        }
        for (int i = 0; i < marks.size(); i++) {
            JsonNode mark = marks.get(i);
            if (mark == null || !mark.isString() || !ALLOWED_MARKS.contains(mark.asString())) {
                errors.add(path + ".marks[" + i + "] must be one of: bold, italic, underline, inline_code");
            }
        }
    }

    private boolean enterNode(String path) {
        nodeCount++;
        if (nodeCount > MAX_DOC_NODES) {
            errors.add("rich_text content exceeds maximum node count of " + MAX_DOC_NODES);
            return false;
        }
        return true;
    }

    private void rejectUnknownFields(JsonNode node, Set<String> allowed, String path) {
        for (String field : node.propertyNames()) {
            if (!allowed.contains(field)) {
                errors.add(path + " contains unsupported field '" + field + "'");
            }
        }
    }

    private void requireString(JsonNode node, String field, String path) {
        if (!node.has(field) || !node.get(field).isString()) {
            errors.add(path + "." + field + " is required and must be a string");
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || !value.isString()) return null;
        return value.asString();
    }

    static boolean isAllowedHref(String href) {
        String trimmed = href.trim();
        if (trimmed.isEmpty()) return false;
        if (trimmed.startsWith("/") && !trimmed.startsWith("//")) return true; // relative
        if (trimmed.startsWith("#")) return true;
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null) return false;
            return ALLOWED_URL_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean containsUnsafeMarkup(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("<script") || lower.contains("javascript:") || lower.contains("data:")
                || lower.contains("onerror=") || lower.contains("onload=") || lower.contains("<iframe")
                || lower.contains("<style");
    }
}
