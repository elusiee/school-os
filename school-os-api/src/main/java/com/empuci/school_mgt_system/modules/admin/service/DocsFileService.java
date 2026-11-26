package com.empuci.school_mgt_system.modules.admin.service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * File-backed handbook editor. Articles are JSON files in the docs portal's content directory;
 * the platform database holds no article content or published snapshots. Every successful write
 * rebuilds {@code manifest.json} so the static portal can read the same content without an API.
 */
@Slf4j
@Service
public class DocsFileService {

    private static final String MANIFEST = "manifest.json";
    private static final int MAX_SLUG_CHARS = 100;
    private static final int MAX_TITLE_CHARS = 160;
    private static final int MAX_SUMMARY_CHARS = 400;
    private static final int MAX_EVIDENCE_CHARS = 240;
    private static final int MAX_TAG_CHARS = 60;
    private static final int MAX_TAGS = 20;
    private static final int MAX_TEXT_CHARS = 50_000;
    private static final int MAX_BLOCKS = 500;
    private static final int MAX_ITEMS = 200;
    private static final int MAX_FILE_BYTES = 5 * 1024 * 1024;

    private static final Set<String> GROUPS = Set.of("start", "access", "modules", "workflows", "help");
    private static final Set<String> TOP_LEVEL = Set.of(
            "slug", "title", "group", "order", "summary", "evidence", "tags", "blocks");
    private static final Set<String> CARD_KEYS = Set.of("kicker", "title", "body", "href");
    private static final Set<String> META_FIELDS = Set.of(
            "slug", "title", "group", "order", "summary", "evidence", "tags");

    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
    private static final Pattern HTML_TAG = Pattern.compile("<\\s*/?\\s*[A-Za-z][^>]*>|<![\\s-]");
    private static final Pattern DANGEROUS_PROTOCOL = Pattern.compile("(?i)\\b(javascript|vbscript|data|file):");
    private static final Pattern SCHEME = Pattern.compile("(?i)^([a-z][a-z0-9+.-]*):.*");
    private static final Pattern MARKDOWN_LINK = Pattern.compile("\\[([^\\]\\n]*)\\]\\(([^)\\n]*)\\)");

    private static final Map<String, Integer> GROUP_ORDER = Map.of(
            "start", 1, "access", 2, "modules", 3, "workflows", 4, "help", 5);
    private static final Comparator<JsonNode> ARTICLE_ORDER = Comparator
            .comparingInt((JsonNode a) -> GROUP_ORDER.getOrDefault(a.path("group").asText(), 99))
            .thenComparingInt(a -> a.path("order").asInt())
            .thenComparing(a -> a.path("title").asText(), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(a -> a.path("slug").asText());

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    private final PlatformAuditLogService auditLog;
    private final Path configuredDir;

    public DocsFileService(PlatformAuditLogService auditLog,
                           @Value("${app.docs.content-dir:../school-os-doc/content}") String contentDir) {
        this.auditLog = auditLog;
        this.configuredDir = Path.of(contentDir).toAbsolutePath().normalize();
    }

    /** All article files in the content directory (never manifest.json or nested data/ files). */
    public synchronized List<JsonNode> listArticles() {
        return loadArticles(requireContentDir());
    }

    /** A single article file, or 404 when it does not exist. */
    public synchronized JsonNode getArticle(String slug) {
        String safeSlug = validateSlug(slug, "slug");
        Path dir = requireContentDir();
        Path file = articlePath(dir, safeSlug);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Handbook article not found.");
        }
        return parseArticle(file, safeSlug);
    }

    /** Validates and writes one article file, then rebuilds the manifest. */
    public synchronized JsonNode putArticle(String slug, JsonNode request, UUID adminId) {
        String safeSlug = validateSlug(slug, "slug");
        JsonNode clean = validateArticle(request, safeSlug);
        byte[] json = jsonBytes(clean);

        Path dir = requireContentDir();
        Path file = articlePath(dir, safeSlug);
        assertWritable(file);
        try {
            writeAtomic(dir, file, json);
            regenerateManifest(dir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not write handbook article " + safeSlug, ex);
        }
        auditLog.record(adminId, null, null, "DOCS_FILE_SAVED", "DOCS", null,
                "Saved handbook article " + safeSlug, null, null, Map.of("slug", safeSlug));
        return clean;
    }

    /** Removes one article file and rebuilds the manifest. */
    public synchronized void deleteArticle(String slug, UUID adminId) {
        String safeSlug = validateSlug(slug, "slug");
        Path dir = requireContentDir();
        Path file = articlePath(dir, safeSlug);
        assertWritable(file);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Handbook article not found.");
        }
        try {
            Files.delete(file);
            regenerateManifest(dir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not delete handbook article " + safeSlug, ex);
        }
        auditLog.record(adminId, null, null, "DOCS_FILE_DELETED", "DOCS", null,
                "Deleted handbook article " + safeSlug, null, null, Map.of("slug", safeSlug));
    }

    // ---------------------------------------------------------------- storage

    private Path requireContentDir() {
        if (!Files.isDirectory(configuredDir) || Files.isSymbolicLink(configuredDir)) {
            throw new IllegalStateException(
                    "Configured docs content directory is not a real directory: " + configuredDir);
        }
        try {
            return configuredDir.toRealPath();
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot resolve docs content directory: " + configuredDir, ex);
        }
    }

    private static Path articlePath(Path dir, String slug) {
        Path file = dir.resolve(slug + ".json").normalize();
        if (!dir.equals(file.getParent()) || !file.startsWith(dir)) {
            throw badRequest("Invalid article path.");
        }
        return file;
    }

    private static void assertWritable(Path file) {
        if (Files.isSymbolicLink(file)) {
            throw badRequest("Symbolic links are not allowed for handbook files.");
        }
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw badRequest("The handbook file path is not a regular file.");
        }
    }

    private static void writeAtomic(Path dir, Path target, byte[] bytes) throws IOException {
        Path temp = Files.createTempFile(dir, ".docs-", ".tmp");
        try {
            Files.write(temp, bytes, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private List<JsonNode> loadArticles(Path dir) {
        List<JsonNode> articles = new ArrayList<>();
        try (Stream<Path> paths = Files.list(dir)) {
            for (Path file : paths.sorted().toList()) {
                String name = file.getFileName().toString();
                if (name.equals(MANIFEST) || !name.endsWith(".json")) continue;
                if (Files.isSymbolicLink(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                if (!dir.equals(file.toAbsolutePath().normalize().getParent())) continue;
                try {
                    JsonNode node = MAPPER.readTree(file);
                    if (node != null && node.isObject() && node.path("slug").isTextual()) {
                        articles.add(node);
                    }
                } catch (RuntimeException ex) {
                    log.warn("Skipping invalid handbook article file {}", name, ex);
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot list docs content directory: " + dir, ex);
        }
        articles.sort(ARTICLE_ORDER);
        return articles;
    }

    private JsonNode parseArticle(Path file, String slug) {
        JsonNode node;
        try {
            node = MAPPER.readTree(file);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Handbook article file is invalid: " + slug, ex);
        }
        if (node == null || !node.isObject() || !slug.equals(node.path("slug").asText())) {
            throw new IllegalStateException("Handbook article file does not match its slug: " + slug);
        }
        return node;
    }

    private void regenerateManifest(Path dir) throws IOException {
        ArrayNode manifest = MAPPER.createArrayNode();
        for (JsonNode article : loadArticles(dir)) {
            ObjectNode entry = MAPPER.createObjectNode();
            for (String field : META_FIELDS) {
                JsonNode value = article.get(field);
                if (value != null && !value.isNull()) {
                    entry.set(field, value.deepCopy());
                }
            }
            manifest.add(entry);
        }
        String json = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(manifest) + "\n";
        writeAtomic(dir, dir.resolve(MANIFEST), json.getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------- validation

    private static JsonNode validateArticle(JsonNode request, String pathSlug) {
        if (request == null || !request.isObject()) throw badRequest("Article must be a JSON object.");
        ObjectNode article = (ObjectNode) request;
        allowedKeys(article, TOP_LEVEL, "article");

        String slug = textField(article, "slug", "article", MAX_SLUG_CHARS, true, true);
        validateSlug(slug, "article.slug");
        if ("manifest".equals(slug)) throw badRequest("Reserved article slug: manifest");
        if (!slug.equals(pathSlug)) throw badRequest("The body slug must match the URL slug.");

        String group = textField(article, "group", "article", 40, true, true);
        if (!GROUPS.contains(group)) throw badRequest("Invalid article group: " + group);
        JsonNode order = article.get("order");
        if (order == null || !order.isIntegralNumber() || !order.canConvertToInt()) {
            throw badRequest("article.order must be an integer.");
        }

        ObjectNode clean = MAPPER.createObjectNode();
        clean.put("slug", slug);
        clean.put("title", textField(article, "title", "article", MAX_TITLE_CHARS, true, true));
        clean.put("group", group);
        clean.put("order", order.intValue());
        clean.put("summary", textField(article, "summary", "article", MAX_SUMMARY_CHARS, false, false));
        clean.put("evidence", textField(article, "evidence", "article", MAX_EVIDENCE_CHARS, false, false));
        clean.set("tags", validateTags(article.get("tags")));
        clean.set("blocks", validateBlocks(article.get("blocks")));

        byte[] bytes = jsonBytes(clean);
        if (bytes.length > MAX_FILE_BYTES) throw badRequest("Article is too large.");
        return clean;
    }

    private static String validateSlug(String slug, String where) {
        if (slug == null || !SLUG.matcher(slug).matches() || slug.length() > MAX_SLUG_CHARS) {
            throw badRequest("Invalid article slug: " + slug);
        }
        if ("manifest".equals(slug)) throw badRequest("Reserved article slug: manifest");
        return slug;
    }

    private static ArrayNode validateTags(JsonNode node) {
        if (node == null || !node.isArray()) throw badRequest("article.tags must be an array.");
        if (node.size() > MAX_TAGS) throw badRequest("article.tags has too many entries.");
        ArrayNode tags = MAPPER.createArrayNode();
        for (JsonNode tag : node) {
            if (!tag.isTextual()) throw badRequest("article.tags entries must be strings.");
            String value = tag.asText();
            if (value.length() > MAX_TAG_CHARS) throw badRequest("A tag is too long.");
            assertSafeText(value, "article.tags");
            tags.add(value);
        }
        return tags;
    }

    private static JsonNode validateBlocks(JsonNode node) {
        if (node == null || !node.isArray()) throw badRequest("article.blocks must be an array.");
        if (node.size() > MAX_BLOCKS) throw badRequest("article.blocks has too many entries.");
        ArrayNode blocks = MAPPER.createArrayNode();
        for (int i = 0; i < node.size(); i++) {
            blocks.add(validateBlock(node.get(i), "blocks[" + i + "]"));
        }
        return blocks;
    }

    private static JsonNode validateBlock(JsonNode node, String where) {
        if (node == null || !node.isObject()) throw badRequest(where + " must be an object.");
        ObjectNode block = (ObjectNode) node;
        String type = textField(block, "type", where, 40, true, true);
        switch (type) {
            case "heading" -> {
                allowedKeys(block, Set.of("type", "level", "id", "text"), where);
                JsonNode level = block.get("level");
                if (level == null || !level.isIntegralNumber() || !level.canConvertToInt()
                        || level.asInt() < 2 || level.asInt() > 4) {
                    throw badRequest(where + ".level must be 2, 3 or 4.");
                }
                textField(block, "id", where, 120, false, false);
                textField(block, "text", where, MAX_TEXT_CHARS, true, false);
            }
            case "paragraph" -> {
                allowedKeys(block, Set.of("type", "text", "class"), where);
                textField(block, "text", where, MAX_TEXT_CHARS, true, false);
                textField(block, "class", where, 120, false, false);
            }
            case "lead" -> {
                allowedKeys(block, Set.of("type", "text"), where);
                textField(block, "text", where, MAX_TEXT_CHARS, true, false);
            }
            case "list" -> {
                allowedKeys(block, Set.of("type", "ordered", "items"), where);
                boolField(block, "ordered", where, false);
                stringArray(block.get("items"), where + ".items");
            }
            case "steps" -> {
                allowedKeys(block, Set.of("type", "items"), where);
                JsonNode items = requireArray(block.get("items"), where + ".items");
                for (int i = 0; i < items.size(); i++) {
                    JsonNode item = items.get(i);
                    String itemWhere = where + ".items[" + i + "]";
                    if (item.isTextual()) {
                        assertSafeText(item.asText(), itemWhere);
                    } else if (item.isObject()) {
                        allowedKeys((ObjectNode) item, Set.of("title", "body"), itemWhere);
                        textField((ObjectNode) item, "title", itemWhere, MAX_TEXT_CHARS, true, false);
                        textField((ObjectNode) item, "body", itemWhere, MAX_TEXT_CHARS, false, false);
                    } else {
                        throw badRequest(itemWhere + " must be a string or an object.");
                    }
                }
            }
            case "table" -> {
                allowedKeys(block, Set.of("type", "headers", "rows", "class"), where);
                stringArray(block.get("headers"), where + ".headers");
                JsonNode rows = requireArray(block.get("rows"), where + ".rows");
                for (int i = 0; i < rows.size(); i++) {
                    stringArray(rows.get(i), where + ".rows[" + i + "]");
                }
                textField(block, "class", where, 120, false, false);
            }
            case "callout" -> {
                allowedKeys(block, Set.of("type", "tone", "title", "paragraphs"), where);
                String tone = textField(block, "tone", where, 40, true, true);
                if (!Set.of("note", "tip", "warning", "evidence").contains(tone)) {
                    throw badRequest(where + ".tone is invalid.");
                }
                textField(block, "title", where, MAX_TITLE_CHARS, false, false);
                stringArray(block.get("paragraphs"), where + ".paragraphs");
            }
            case "figure" -> {
                allowedKeys(block, Set.of("type", "src", "alt", "caption"), where);
                safeUrlField(block, "src", where);
                textField(block, "alt", where, MAX_SUMMARY_CHARS, false, false);
                textField(block, "caption", where, MAX_SUMMARY_CHARS, false, false);
            }
            case "faq" -> {
                allowedKeys(block, Set.of("type", "items"), where);
                JsonNode items = requireArray(block.get("items"), where + ".items");
                for (int i = 0; i < items.size(); i++) {
                    String itemWhere = where + ".items[" + i + "]";
                    if (items.get(i) == null || !items.get(i).isObject()) {
                        throw badRequest(itemWhere + " must be an object.");
                    }
                    ObjectNode item = (ObjectNode) items.get(i);
                    allowedKeys(item, Set.of("summary", "body"), itemWhere);
                    textField(item, "summary", itemWhere, MAX_SUMMARY_CHARS, true, false);
                    textField(item, "body", itemWhere, MAX_TEXT_CHARS, true, false);
                }
            }
            case "code" -> {
                allowedKeys(block, Set.of("type", "text"), where);
                textField(block, "text", where, MAX_TEXT_CHARS, true, false);
            }
            case "cardGrid", "twoCol" -> {
                allowedKeys(block, Set.of("type", "cards"), where);
                JsonNode cards = requireArray(block.get("cards"), where + ".cards");
                for (int i = 0; i < cards.size(); i++) {
                    String cardWhere = where + ".cards[" + i + "]";
                    if (cards.get(i) == null || !cards.get(i).isObject()) {
                        throw badRequest(cardWhere + " must be an object.");
                    }
                    ObjectNode card = (ObjectNode) cards.get(i);
                    allowedKeys(card, CARD_KEYS, cardWhere);
                    textField(card, "kicker", cardWhere, MAX_SUMMARY_CHARS, false, false);
                    textField(card, "title", cardWhere, MAX_TITLE_CHARS, true, false);
                    textField(card, "body", cardWhere, MAX_TEXT_CHARS, true, false);
                    safeUrlField(card, "href", cardWhere);
                }
            }
            case "hero" -> {
                allowedKeys(block, Set.of("type", "eyebrow", "title", "text", "actions"), where);
                textField(block, "eyebrow", where, MAX_SUMMARY_CHARS, false, false);
                textField(block, "title", where, MAX_TITLE_CHARS, true, false);
                textField(block, "text", where, MAX_TEXT_CHARS, true, false);
                JsonNode actions = requireArray(block.get("actions"), where + ".actions");
                for (int i = 0; i < actions.size(); i++) {
                    String actionWhere = where + ".actions[" + i + "]";
                    if (actions.get(i) == null || !actions.get(i).isObject()) {
                        throw badRequest(actionWhere + " must be an object.");
                    }
                    ObjectNode action = (ObjectNode) actions.get(i);
                    allowedKeys(action, Set.of("label", "href", "primary"), actionWhere);
                    textField(action, "label", actionWhere, MAX_TITLE_CHARS, true, false);
                    safeUrlField(action, "href", actionWhere);
                    boolField(action, "primary", actionWhere, false);
                }
            }
            case "checklist" -> {
                allowedKeys(block, Set.of("type", "id", "steps"), where);
                textField(block, "id", where, 120, true, true);
                JsonNode steps = requireArray(block.get("steps"), where + ".steps");
                for (int i = 0; i < steps.size(); i++) {
                    String stepWhere = where + ".steps[" + i + "]";
                    if (steps.get(i) == null || !steps.get(i).isObject()) {
                        throw badRequest(stepWhere + " must be an object.");
                    }
                    ObjectNode step = (ObjectNode) steps.get(i);
                    allowedKeys(step, Set.of("id", "title", "meta", "optional"), stepWhere);
                    textField(step, "id", stepWhere, 120, true, true);
                    textField(step, "title", stepWhere, MAX_TITLE_CHARS, true, false);
                    textField(step, "meta", stepWhere, MAX_SUMMARY_CHARS, true, false);
                    boolField(step, "optional", stepWhere, false);
                }
            }
            case "permissionTable" -> {
                allowedKeys(block, Set.of("type"), where);
            }
            case "action" -> {
                allowedKeys(block, Set.of("type", "label", "openSearch"), where);
                textField(block, "label", where, MAX_TITLE_CHARS, true, false);
                boolField(block, "openSearch", where, false);
            }
            default -> throw badRequest(where + ".type is not a supported block type: " + type);
        }
        return block.deepCopy();
    }

    private static void allowedKeys(ObjectNode node, Set<String> allowed, String where) {
        for (String field : node.propertyNames()) {
            if (!allowed.contains(field)) {
                throw badRequest(where + " has an unknown property: " + field);
            }
        }
    }

    private static String textField(ObjectNode node, String field, String where,
                                    int max, boolean required, boolean nonBlank) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            if (required) throw badRequest(where + "." + field + " is required.");
            return "";
        }
        if (!value.isTextual()) throw badRequest(where + "." + field + " must be a string.");
        String text = value.asText();
        if (text.length() > max) throw badRequest(where + "." + field + " is too long.");
        if (nonBlank && text.isBlank()) throw badRequest(where + "." + field + " must not be blank.");
        assertSafeText(text, where + "." + field);
        return text;
    }

    private static void safeUrlField(ObjectNode node, String field, String where) {
        String url = textField(node, field, where, 2000, true, true);
        assertUrlShape(url, where + "." + field);
    }

    private static void boolField(ObjectNode node, String field, String where, boolean required) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            if (required) throw badRequest(where + "." + field + " is required.");
            return;
        }
        if (!value.isBoolean()) throw badRequest(where + "." + field + " must be a boolean.");
    }

    private static JsonNode requireArray(JsonNode value, String where) {
        if (value == null || !value.isArray()) throw badRequest(where + " must be an array.");
        if (value.size() > MAX_ITEMS) throw badRequest(where + " has too many entries.");
        return value;
    }

    private static void stringArray(JsonNode value, String where) {
        JsonNode array = requireArray(value, where);
        for (JsonNode item : array) {
            if (!item.isTextual()) throw badRequest(where + " entries must be strings.");
            assertSafeText(item.asText(), where);
        }
    }

    /** Rejects raw HTML and unsafe URLs, including obfuscated markup-link targets. */
    private static void assertSafeText(String value, String where) {
        if (HTML_TAG.matcher(value).find()) throw badRequest(where + " must not contain HTML tags.");
        if (DANGEROUS_PROTOCOL.matcher(value.replaceAll("\\s+", "")).find()) {
            throw badRequest(where + " must not contain a javascript: or data: URL.");
        }
        Matcher links = MARKDOWN_LINK.matcher(value);
        while (links.find()) {
            assertUrlShape(links.group(2), where);
        }
    }

    private static void assertUrlShape(String target, String where) {
        String compact = target.replaceAll("\\s+", "");
        if (compact.isEmpty() || compact.contains("<") || compact.contains(">")
                || compact.contains("\"") || compact.contains("'") || compact.contains("\\")) {
            throw badRequest(where + " contains an invalid link target.");
        }
        Matcher scheme = SCHEME.matcher(compact);
        if (scheme.matches()) {
            String name = scheme.group(1).toLowerCase(Locale.ROOT);
            if (!name.equals("http") && !name.equals("https") && !name.equals("mailto")) {
                throw badRequest(where + " uses a forbidden URL scheme.");
            }
            return;
        }
        if (compact.startsWith("#") || compact.startsWith("/") || compact.startsWith("./")
                || compact.startsWith("../")) {
            return;
        }
        if (compact.indexOf(':') >= 0) throw badRequest(where + " contains an invalid link target.");
    }

    private static byte[] jsonBytes(JsonNode node) {
        return MAPPER.writeValueAsString(node).getBytes(StandardCharsets.UTF_8);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
