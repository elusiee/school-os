package com.empuci.school_mgt_system.modules.admin.service.websitecms.blocks;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Validates CMS page/article block documents.
 * - Accepts legacy v1 flat blocks for existing types (backward compatible).
 * - Accepts v2 envelope blocks ({id,type,props,style}).
 * - Strictly validates rich_text blocks (cms-richtext-v1).
 * - Rejects unknown block types and malformed structures.
 */
public final class CmsBlockValidator {

    public static final int MAX_BLOCKS = 100;
    public static final int MAX_TOTAL_NODES = 4000;

    private static final Set<String> KNOWN_TYPES = Set.of(
            "hero", "text", "heading", "features", "cta", "image", "rich_text"
    );
    private static final Set<String> V2_ENVELOPE_FIELDS = Set.of("id", "type", "props", "style");
    private static final Set<String> ALLOWED_STYLE_KEYS = Set.of("background", "textColor", "align", "paddingY", "maxWidth", "hideOnMobile");
    private static final Set<String> ALLOWED_ALIGNS = Set.of("left", "center", "right");
    private static final Set<String> ALLOWED_PADDING = Set.of("none", "sm", "md", "lg");
    private static final Set<String> ALLOWED_WIDTHS = Set.of("narrow", "default", "wide");
    private static final Set<String> ALLOWED_BACKGROUNDS = Set.of("default", "muted", "brand", "dark", "white");

    private CmsBlockValidator() {}

    public static ValidationResult validate(JsonNode blocks) {
        List<String> errors = new ArrayList<>();
        if (blocks == null || blocks.isNull()) {
            return new ValidationResult(true, List.of()); // service normalizes null to []
        }
        if (!blocks.isArray()) {
            errors.add("blocks must be a JSON array");
            return new ValidationResult(false, errors);
        }
        if (blocks.size() > MAX_BLOCKS) {
            errors.add("blocks must not contain more than " + MAX_BLOCKS + " items");
            return new ValidationResult(false, errors);
        }
        int totalNodes = 0;
        for (int i = 0; i < blocks.size(); i++) {
            JsonNode block = blocks.get(i);
            String path = "blocks[" + i + "]";
            if (block == null || !block.isObject()) {
                errors.add(path + " must be an object");
                continue;
            }
            String type = textOrNull(block, "type");
            if (type == null || type.isBlank()) {
                errors.add(path + ".type is required");
                continue;
            }
            if (!KNOWN_TYPES.contains(type)) {
                errors.add(path + ".type '" + type + "' is not supported");
                continue;
            }
            totalNodes++;
            totalNodes += countNodes(block);
            if (totalNodes > MAX_TOTAL_NODES) {
                errors.add("blocks payload is too large");
                break;
            }

            boolean v2 = isV2Envelope(block);
            if (v2) {
                validateV2Envelope(block, path, errors);
            }

            switch (type) {
                case "rich_text" -> validateRichTextBlock(block, path, v2, errors);
                case "hero" -> validateHero(block, path, v2, errors);
                case "text" -> validateText(block, path, v2, errors);
                case "heading" -> validateHeading(block, path, v2, errors);
                case "features" -> validateFeatures(block, path, v2, errors);
                case "cta" -> validateCta(block, path, v2, errors);
                case "image" -> validateImage(block, path, v2, errors);
                default -> { }
            }
        }
        return new ValidationResult(errors.isEmpty(), List.copyOf(errors));
    }

    public record ValidationResult(boolean valid, List<String> errors) {
        public String message() { return String.join("; ", errors); }
    }

    private static void validateRichTextBlock(JsonNode block, String path, boolean v2, List<String> errors) {
        JsonNode content = v2 ? getProp(block, "content") : block.get("content");
        if (content == null || content.isNull()) {
            errors.add(path + " rich_text content is required");
            return;
        }
        RichTextValidator.ValidationResult result = RichTextValidator.validate(content);
        if (!result.valid()) {
            for (String err : result.errors()) {
                errors.add(path + ": " + err);
            }
        }
    }

    private static void validateHero(JsonNode block, String path, boolean v2, List<String> errors) {
        // Legacy-compatible: heading/subheading/ctaLabel/ctaUrl optional strings.
        validateOptionalString(propsOrSelf(block, v2), "heading", path, errors);
        validateOptionalString(propsOrSelf(block, v2), "subheading", path, errors);
        validateOptionalString(propsOrSelf(block, v2), "ctaLabel", path, errors);
        validateOptionalString(propsOrSelf(block, v2), "ctaUrl", path, errors);
        validateOptionalUrl(propsOrSelf(block, v2), "ctaUrl", path, errors);
    }

    private static void validateText(JsonNode block, String path, boolean v2, List<String> errors) {
        validateOptionalString(propsOrSelf(block, v2), "content", path, errors);
    }

    private static void validateHeading(JsonNode block, String path, boolean v2, List<String> errors) {
        validateOptionalString(propsOrSelf(block, v2), "text", path, errors);
        JsonNode level = propsOrSelf(block, v2).get("level");
        if (level != null && !level.isNull() && !(level.isInt() && level.asInt() >= 1 && level.asInt() <= 6)) {
            errors.add(path + ".level must be an integer between 1 and 6");
        }
    }

    private static void validateFeatures(JsonNode block, String path, boolean v2, List<String> errors) {
        JsonNode items = propsOrSelf(block, v2).get("items");
        if (items == null || items.isNull()) return;
        if (!items.isArray()) { errors.add(path + ".items must be an array"); return; }
        if (items.size() > 50) { errors.add(path + ".items has too many entries"); return; }
        for (int i = 0; i < items.size(); i++) {
            JsonNode item = items.get(i);
            if (item == null || !item.isObject()) { errors.add(path + ".items[" + i + "] must be an object"); continue; }
            String p = path + ".items[" + i + "]";
            validateOptionalString(item, "title", p, errors);
            validateOptionalString(item, "description", p, errors);
            validateOptionalString(item, "actionLabel", p, errors);
            validateOptionalString(item, "actionUrl", p, errors);
            validateOptionalUrl(item, "actionUrl", p, errors);
        }
    }

    private static void validateCta(JsonNode block, String path, boolean v2, List<String> errors) {
        JsonNode n = propsOrSelf(block, v2);
        validateOptionalString(n, "heading", path, errors);
        validateOptionalString(n, "text", path, errors);
        validateOptionalString(n, "primaryLabel", path, errors);
        validateOptionalString(n, "primaryUrl", path, errors);
        validateOptionalString(n, "secondaryLabel", path, errors);
        validateOptionalString(n, "secondaryUrl", path, errors);
        validateOptionalUrl(n, "primaryUrl", path, errors);
        validateOptionalUrl(n, "secondaryUrl", path, errors);
    }

    private static void validateImage(JsonNode block, String path, boolean v2, List<String> errors) {
        JsonNode n = propsOrSelf(block, v2);
        validateOptionalString(n, "src", path, errors);
        validateOptionalString(n, "alt", path, errors);
        validateOptionalString(n, "caption", path, errors);
        validateOptionalUrl(n, "src", path, errors);
    }

    private static void validateV2Envelope(JsonNode block, String path, List<String> errors) {
        // id optional but if present must be string
        JsonNode id = block.get("id");
        if (id != null && !id.isNull() && !id.isString()) errors.add(path + ".id must be a string");
        JsonNode props = block.get("props");
        if (props != null && !props.isNull() && !props.isObject()) errors.add(path + ".props must be an object");
        JsonNode style = block.get("style");
        if (style != null && !style.isNull()) {
            if (!style.isObject()) {
                errors.add(path + ".style must be an object");
            } else {
                for (String field : style.propertyNames()) {
                    if (!ALLOWED_STYLE_KEYS.contains(field)) {
                        errors.add(path + ".style." + field + " is not supported");
                    }
                }
                validateOptionalEnum(style, "align", ALLOWED_ALIGNS, path + ".style", errors);
                validateOptionalEnum(style, "paddingY", ALLOWED_PADDING, path + ".style", errors);
                validateOptionalEnum(style, "maxWidth", ALLOWED_WIDTHS, path + ".style", errors);
                validateOptionalEnum(style, "background", ALLOWED_BACKGROUNDS, path + ".style", errors);
                JsonNode hide = style.get("hideOnMobile");
                if (hide != null && !hide.isNull() && !hide.isBoolean()) errors.add(path + ".style.hideOnMobile must be a boolean");
                validateOptionalString(style, "textColor", path + ".style", errors);
            }
        }
    }

    private static boolean isV2Envelope(JsonNode block) {
        return block.has("props") && block.get("props") != null && block.get("props").isObject();
    }

    private static JsonNode propsOrSelf(JsonNode block, boolean v2) {
        if (v2) {
            JsonNode props = block.get("props");
            return (props != null && props.isObject()) ? props : block;
        }
        return block;
    }

    private static JsonNode getProp(JsonNode block, String name) {
        JsonNode props = block.get("props");
        if (props != null && props.isObject()) return props.get(name);
        return null;
    }

    private static void validateOptionalString(JsonNode node, String field, String path, List<String> errors) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) return;
        if (!v.isString()) errors.add(path + "." + field + " must be a string");
    }

    private static void validateOptionalEnum(JsonNode node, String field, Set<String> allowed, String path, List<String> errors) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) return;
        if (!v.isString() || !allowed.contains(v.asString())) {
            errors.add(path + "." + field + " must be one of: " + String.join(", ", allowed));
        }
    }

    private static void validateOptionalUrl(JsonNode node, String field, String path, List<String> errors) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || !v.isString()) return;
        String url = v.asString().trim();
        if (url.isEmpty()) return;
        if (!RichTextValidator.isAllowedHref(url)) {
            // allow relative/https/http/mailto/tel only (same policy as rich text links)
            errors.add(path + "." + field + " has an unsupported or unsafe URL");
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || !value.isString()) return null;
        return value.asString();
    }

    private static int countNodes(JsonNode node) {
        if (node == null || node.isNull()) return 0;
        int count = 1;
        if (node.isObject()) {
            for (String f : node.propertyNames()) count += countNodes(node.get(f));
        } else if (node.isArray()) {
            for (JsonNode item : node) count += countNodes(item);
        }
        return count;
    }
}
