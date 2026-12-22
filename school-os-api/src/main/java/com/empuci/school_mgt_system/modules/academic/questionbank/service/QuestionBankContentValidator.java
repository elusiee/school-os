package com.empuci.school_mgt_system.modules.academic.questionbank.service;

import com.empuci.school_mgt_system.modules.academic.questionbank.dto.QuestionUpsertRequest;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class QuestionBankContentValidator {

    private static final Set<String> RICH_ROOT_FIELDS = Set.of("format", "blocks");
    private static final Set<String> MARKS = Set.of("bold", "italic", "underline", "code");
    private static final int MAX_BLOCKS = 300;
    private static final int MAX_PROMPT_CHARS = 20000;
    private static final BigDecimal MAX_MARKS = new BigDecimal("999999.99");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Pattern UNSAFE_LATEX = Pattern.compile(
            "\\\\(?:html\\w*|href|url|includegraphics|class|style|require|def|newcommand|input|write|special)\\b",
            Pattern.CASE_INSENSITIVE);

    public ValidatedContent validate(QuestionUpsertRequest request) {
        if (request == null || request.questionType() == null || request.subjectId() == null) {
            throw new IllegalArgumentException("questionType and subjectId are required");
        }
        if (request.maxMarks() == null || request.maxMarks().signum() <= 0
                || request.maxMarks().scale() > 2 || request.maxMarks().compareTo(MAX_MARKS) > 0) {
            throw new IllegalArgumentException("maxMarks must be between 0.01 and 999999.99 with at most two decimal places");
        }
        JsonNode prompt = request.prompt();
        validatePrompt(prompt);
        JsonNode options = request.options();
        if (options == null || options.isNull()) {
            options = emptyArray();
        }
        JsonNode answerKey = request.answerKey();
        JsonNode markingRules = request.markingRules();
        if (markingRules == null || markingRules.isNull()) {
            markingRules = emptyObject();
        }

        Set<String> optionIds = validateOptions(request.questionType(), options);
        validateAnswerKey(request.questionType(), answerKey, optionIds, options);
        validateMarkingRules(request.questionType(), markingRules, request.maxMarks());

        String promptText = extractPromptText(prompt).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (request.questionType() == QuestionType.FILL_IN_THE_BLANK
                && answerKey != null && answerKey.has("blanks")) {
            for (JsonNode blank : answerKey.get("blanks")) {
                String marker = "{{" + blank.path("id").asString().toLowerCase(Locale.ROOT) + "}}";
                if (!promptText.contains(marker)) {
                    throw new IllegalArgumentException("Each fill-in-the-blank answer group needs a matching {{blank-id}} marker in the prompt.");
                }
            }
        }
        String canonical = request.questionType() + "|" + request.subjectId() + "|"
                + request.classId() + "|" + promptText;
        return new ValidatedContent(prompt, options, answerKey, markingRules, promptText, sha256(canonical));
    }

    private static void validatePrompt(JsonNode prompt) {
        if (prompt == null || !prompt.isObject()) {
            throw new IllegalArgumentException("prompt must be a structured rich-text object");
        }
        rejectUnknown(prompt, RICH_ROOT_FIELDS, "prompt");
        if (!"assessment-richtext-v1".equals(text(prompt, "format"))) {
            throw new IllegalArgumentException("prompt.format must be 'assessment-richtext-v1'");
        }
        JsonNode blocks = prompt.get("blocks");
        if (blocks == null || !blocks.isArray() || blocks.isEmpty() || blocks.size() > MAX_BLOCKS) {
            throw new IllegalArgumentException("prompt.blocks must contain between 1 and 300 blocks");
        }
        int textLength = 0;
        for (int i = 0; i < blocks.size(); i++) {
            JsonNode block = blocks.get(i);
            if (block == null || !block.isObject()) {
                throw new IllegalArgumentException("prompt.blocks[" + i + "] must be an object");
            }
            String type = text(block, "type");
            switch (type == null ? "" : type) {
                case "paragraph" -> {
                    rejectUnknown(block, Set.of("type", "text", "marks"), "prompt.blocks[" + i + "]");
                    textLength += requireText(block, "text", "paragraph");
                    validateMarks(block.get("marks"));
                }
                case "heading" -> {
                    rejectUnknown(block, Set.of("type", "level", "text", "marks"), "prompt.blocks[" + i + "]");
                    JsonNode level = block.get("level");
                    if (level == null || !level.isInt() || level.asInt() < 1 || level.asInt() > 4) {
                        throw new IllegalArgumentException("heading level must be between 1 and 4");
                    }
                    textLength += requireText(block, "text", "heading");
                    validateMarks(block.get("marks"));
                }
                case "equation" -> {
                    rejectUnknown(block, Set.of("type", "latex"), "prompt.blocks[" + i + "]");
                    textLength += requireText(block, "latex", "equation");
                    if (text(block, "latex").length() > 1000) {
                        throw new IllegalArgumentException("equation LaTeX must be 1000 characters or fewer");
                    }
                    if (UNSAFE_LATEX.matcher(text(block, "latex")).find()) {
                        throw new IllegalArgumentException("equation contains an unsupported or unsafe LaTeX command");
                    }
                }
                case "media" -> {
                    rejectUnknown(block, Set.of("type", "assetId", "altText", "caption"), "prompt.blocks[" + i + "]");
                    requireUuid(block, "assetId", "media block");
                    textLength += optionalTextLength(block, "altText") + optionalTextLength(block, "caption");
                }
                case "table" -> {
                    rejectUnknown(block, Set.of("type", "rows"), "prompt.blocks[" + i + "]");
                    JsonNode rows = block.get("rows");
                    if (rows == null || !rows.isArray() || rows.isEmpty() || rows.size() > 20) {
                        throw new IllegalArgumentException("table.rows must contain between 1 and 20 rows");
                    }
                    for (JsonNode row : rows) {
                        if (!row.isArray() || row.isEmpty() || row.size() > 8) {
                            throw new IllegalArgumentException("Each table row must contain between 1 and 8 cells");
                        }
                        for (JsonNode cell : row) {
                            if (!cell.isObject()) {
                                throw new IllegalArgumentException("Table cells must be objects");
                            }
                            rejectUnknown(cell, Set.of("text", "marks"), "table cell");
                            textLength += requireText(cell, "text", "table cell");
                            validateMarks(cell.get("marks"));
                        }
                    }
                }
                default -> throw new IllegalArgumentException(
                        "prompt.blocks[" + i + "].type must be paragraph, heading, equation, media or table");
            }
        }
        if (textLength > MAX_PROMPT_CHARS) {
            throw new IllegalArgumentException("Question prompt text exceeds the allowed length");
        }
    }

    private static Set<String> validateOptions(QuestionType type, JsonNode options) {
        Set<String> ids = new HashSet<>();
        switch (type) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE -> {
                if (!options.isArray() || options.size() < 2 || options.size() > 20) {
                    throw new IllegalArgumentException("Choice questions need between 2 and 20 options");
                }
                for (JsonNode option : options) {
                    if (!option.isObject()) throw new IllegalArgumentException("Each option must be an object");
                    rejectUnknown(option, Set.of("id", "text"), "option");
                    String id = uuidText(option, "id", "option");
                    if (!ids.add(id)) throw new IllegalArgumentException("Option identifiers must be unique");
                    if (requireText(option, "text", "option") > 2000) {
                        throw new IllegalArgumentException("Option text must be 2000 characters or fewer");
                    }
                }
            }
            case MATCHING -> {
                if (!options.isObject()) throw new IllegalArgumentException("Matching options must be an object");
                rejectUnknown(options, Set.of("leftItems", "rightItems"), "matching options");
                addItems(options.get("leftItems"), ids, "leftItems");
                addItems(options.get("rightItems"), ids, "rightItems");
                if (ids.size() < 4) throw new IllegalArgumentException("Matching needs at least two pairs");
            }
            case ORDERING -> {
                if (!options.isObject()) throw new IllegalArgumentException("Ordering options must be an object");
                rejectUnknown(options, Set.of("items"), "ordering options");
                addItems(options.get("items"), ids, "items");
                if (ids.size() < 2) throw new IllegalArgumentException("Ordering needs at least two items");
            }
            default -> {
                if (!options.isArray() || !options.isEmpty()) {
                    throw new IllegalArgumentException("This question type does not accept options");
                }
            }
        }
        return ids;
    }

    private static void addItems(JsonNode values, Set<String> ids, String field) {
        if (values == null || !values.isArray() || values.size() < 2 || values.size() > 20) {
            throw new IllegalArgumentException(field + " must contain between 2 and 20 items");
        }
        for (JsonNode value : values) {
            if (!value.isObject()) throw new IllegalArgumentException(field + " entries must be objects");
            rejectUnknown(value, Set.of("id", "text"), field + " item");
            String id = uuidText(value, "id", field + " item");
            if (!ids.add(id)) throw new IllegalArgumentException("Item identifiers must be unique");
            requireText(value, "text", field + " item");
        }
    }

    private static Set<String> itemIds(JsonNode values) {
        Set<String> ids = new HashSet<>();
        if (values != null && values.isArray()) {
            for (JsonNode value : values) {
                if (value.isObject()) ids.add(uuidText(value, "id", "item"));
            }
        }
        return ids;
    }

    private static void validateAnswerKey(QuestionType type, JsonNode key, Set<String> optionIds, JsonNode options) {
        if (type == QuestionType.ESSAY) {
            if (key != null && !key.isNull() && (!key.isObject() || !key.isEmpty())) {
                throw new IllegalArgumentException("Essay answer keys belong in the marking rubric");
            }
            return;
        }
        if (key == null || !key.isObject()) {
            throw new IllegalArgumentException("answerKey is required for this question type");
        }
        switch (type) {
            case SINGLE_CHOICE -> {
                rejectUnknown(key, Set.of("correctOptionId"), "answerKey");
                String correct = uuidText(key, "correctOptionId", "answerKey");
                requireKnownId(correct, optionIds, "correctOptionId");
            }
            case MULTIPLE_CHOICE -> {
                rejectUnknown(key, Set.of("correctOptionIds"), "answerKey");
                JsonNode values = key.get("correctOptionIds");
                Set<String> correct = readUuidArray(values, "correctOptionIds", 1, 20);
                if (!optionIds.containsAll(correct)) {
                    throw new IllegalArgumentException("Every correctOptionId must reference an option");
                }
            }
            case TRUE_FALSE -> {
                rejectUnknown(key, Set.of("value"), "answerKey");
                if (key.get("value") == null || !key.get("value").isBoolean()) {
                    throw new IllegalArgumentException("True/False answerKey.value must be boolean");
                }
            }
            case SHORT_ANSWER -> validateAcceptedAnswers(key, Set.of("acceptedAnswers", "caseSensitive", "manualReview"));
            case FILL_IN_THE_BLANK -> {
                rejectUnknown(key, Set.of("blanks", "manualReview"), "answerKey");
                JsonNode blanks = key.get("blanks");
                if (blanks == null || !blanks.isArray() || blanks.isEmpty() || blanks.size() > 30) {
                    throw new IllegalArgumentException("Fill-in-the-blank requires 1 to 30 blank answer groups");
                }
                Set<String> blankIds = new HashSet<>();
                for (JsonNode blank : blanks) {
                    if (!blank.isObject()) throw new IllegalArgumentException("Each blank must be an object");
                    rejectUnknown(blank, Set.of("id", "acceptedAnswers", "caseSensitive"), "blank");
                    if (!blankIds.add(uuidText(blank, "id", "blank"))) {
                        throw new IllegalArgumentException("Blank identifiers must be unique");
                    }
                    readStringArray(blank.get("acceptedAnswers"), "blank.acceptedAnswers", 1, 50);
                }
                optionalBoolean(key, "manualReview");
            }
            case MATCHING -> {
                rejectUnknown(key, Set.of("pairs"), "answerKey");
                JsonNode pairs = key.get("pairs");
                if (pairs == null || !pairs.isArray() || pairs.isEmpty()) {
                    throw new IllegalArgumentException("Matching answerKey.pairs is required");
                }
                Set<String> leftItems = itemIds(options.get("leftItems"));
                Set<String> rightItems = itemIds(options.get("rightItems"));
                Set<String> left = new HashSet<>();
                Set<String> right = new HashSet<>();
                for (JsonNode pair : pairs) {
                    if (!pair.isObject()) throw new IllegalArgumentException("Each matching answer must be an object");
                    rejectUnknown(pair, Set.of("leftId", "rightId"), "matching answer");
                    String leftId = uuidText(pair, "leftId", "matching answer");
                    String rightId = uuidText(pair, "rightId", "matching answer");
                    requireKnownId(leftId, leftItems, "leftId");
                    requireKnownId(rightId, rightItems, "rightId");
                    if (!left.add(leftId) || !right.add(rightId)) {
                        throw new IllegalArgumentException("Matching answers must use each side item at most once");
                    }
                }
                if (!left.equals(leftItems) || !right.equals(rightItems)) {
                    throw new IllegalArgumentException("Matching answer key must define every pair exactly once");
                }
            }
            case ORDERING -> {
                rejectUnknown(key, Set.of("correctOrder"), "answerKey");
                Set<String> order = readUuidArray(key.get("correctOrder"), "correctOrder", 2, 20);
                if (!order.equals(optionIds)) {
                    throw new IllegalArgumentException("correctOrder must contain each ordering item exactly once");
                }
            }
            case NUMERICAL -> {
                rejectUnknown(key, Set.of("value", "tolerance", "unit", "manualReview"), "answerKey");
                if (key.get("value") == null || !key.get("value").isNumber()
                        || key.get("tolerance") == null || !key.get("tolerance").isNumber()
                        || key.get("tolerance").decimalValue().signum() < 0) {
                    throw new IllegalArgumentException("Numerical answer needs a value and non-negative tolerance");
                }
                if (key.has("unit") && (!key.get("unit").isString() || key.get("unit").asString().length() > 80)) {
                    throw new IllegalArgumentException("Numerical answer unit must be 80 characters or fewer");
                }
                optionalBoolean(key, "manualReview");
            }
            case ESSAY -> throw new IllegalStateException("Essay validation is handled above");
        }
    }

    private static void validateAcceptedAnswers(JsonNode key, Set<String> allowedFields) {
        rejectUnknown(key, allowedFields, "answerKey");
        readStringArray(key.get("acceptedAnswers"), "acceptedAnswers", 1, 50);
        optionalBoolean(key, "caseSensitive");
        optionalBoolean(key, "manualReview");
    }

    private static void validateMarkingRules(QuestionType type, JsonNode rules, BigDecimal maxMarks) {
        if (!rules.isObject()) throw new IllegalArgumentException("markingRules must be an object");
        rejectUnknown(rules, Set.of("partialCredit", "negativeMarking", "rubric"), "markingRules");
        optionalBoolean(rules, "partialCredit");
        if (rules.path("partialCredit").asBoolean(false)
                && !Set.of(QuestionType.MULTIPLE_CHOICE, QuestionType.MATCHING, QuestionType.ORDERING).contains(type)) {
            throw new IllegalArgumentException("Partial credit is supported only for multiple-choice, matching and ordering questions.");
        }
        JsonNode negative = rules.get("negativeMarking");
        if (negative != null && !negative.isNull()
                && (!negative.isNumber() || negative.decimalValue().signum() < 0
                    || negative.decimalValue().compareTo(maxMarks) > 0)) {
            throw new IllegalArgumentException("negativeMarking must be between zero and maxMarks");
        }
        if (type == QuestionType.ESSAY) {
            JsonNode rubric = rules.get("rubric");
            if (rubric == null || !rubric.isArray() || rubric.isEmpty() || rubric.size() > 30) {
                throw new IllegalArgumentException("Essay questions need 1 to 30 rubric criteria");
            }
            BigDecimal rubricTotal = BigDecimal.ZERO;
            for (JsonNode criterion : rubric) {
                if (!criterion.isObject()) throw new IllegalArgumentException("Each rubric criterion must be an object");
                rejectUnknown(criterion, Set.of("name", "description", "maxMarks"), "rubric criterion");
                requireText(criterion, "name", "rubric criterion");
                if (criterion.path("name").asString().length() > 160) {
                    throw new IllegalArgumentException("Rubric criterion names must be 160 characters or fewer");
                }
                if (criterion.has("description")
                        && (!criterion.get("description").isString()
                            || criterion.get("description").asString().length() > 1000)) {
                    throw new IllegalArgumentException("Rubric descriptions must be 1000 characters or fewer");
                }
                JsonNode marks = criterion.get("maxMarks");
                if (marks == null || !marks.isNumber() || marks.decimalValue().signum() <= 0) {
                    throw new IllegalArgumentException("Each rubric criterion needs positive maxMarks");
                }
                rubricTotal = rubricTotal.add(marks.decimalValue());
            }
            if (rubricTotal.compareTo(maxMarks) > 0) {
                throw new IllegalArgumentException("Essay rubric marks cannot exceed the question maxMarks");
            }
        } else if (rules.has("rubric")) {
            throw new IllegalArgumentException("Rubrics are supported only for essay questions");
        }
    }

    private static Set<String> readUuidArray(JsonNode array, String field, int min, int max) {
        if (array == null || !array.isArray() || array.size() < min || array.size() > max) {
            throw new IllegalArgumentException(field + " has an invalid number of entries");
        }
        Set<String> ids = new HashSet<>();
        for (JsonNode item : array) {
            if (!item.isString() || !ids.add(parseUuid(item.asString(), field))) {
                throw new IllegalArgumentException(field + " must contain unique UUID values");
            }
        }
        return ids;
    }

    private static List<String> readStringArray(JsonNode array, String field, int min, int max) {
        if (array == null || !array.isArray() || array.size() < min || array.size() > max) {
            throw new IllegalArgumentException(field + " has an invalid number of entries");
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            if (!item.isString() || item.asString().isBlank() || item.asString().length() > 500) {
                throw new IllegalArgumentException(field + " entries must be non-empty strings up to 500 characters");
            }
            values.add(item.asString().trim());
        }
        return values;
    }

    private static void validateMarks(JsonNode marks) {
        if (marks == null || marks.isNull()) return;
        if (!marks.isArray() || marks.size() > MARKS.size()) {
            throw new IllegalArgumentException("text marks must be an array of supported formatting marks");
        }
        Set<String> found = new HashSet<>();
        for (JsonNode mark : marks) {
            if (!mark.isString() || !MARKS.contains(mark.asString()) || !found.add(mark.asString())) {
                throw new IllegalArgumentException("Unsupported or duplicate text formatting mark");
            }
        }
    }

    private static int requireText(JsonNode node, String field, String where) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw new IllegalArgumentException(where + "." + field + " is required");
        }
        return value.asString().length();
    }

    private static int optionalTextLength(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return 0;
        if (!value.isString() || value.asString().length() > 500) {
            throw new IllegalArgumentException(field + " must be 500 characters or fewer");
        }
        return value.asString().length();
    }

    private static void optionalBoolean(JsonNode node, String field) {
        if (node.has(field) && !node.get(field).isBoolean()) {
            throw new IllegalArgumentException(field + " must be boolean");
        }
    }

    private static String uuidText(JsonNode node, String field, String where) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString()) throw new IllegalArgumentException(where + "." + field + " must be a UUID");
        return parseUuid(value.asString(), where + "." + field);
    }

    private static void requireUuid(JsonNode node, String field, String where) {
        uuidText(node, field, where);
    }

    private static String parseUuid(String value, String field) {
        try {
            return UUID.fromString(value).toString();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(field + " must be a UUID", e);
        }
    }

    private static void requireKnownId(String id, Set<String> known, String field) {
        if (!known.contains(id)) throw new IllegalArgumentException(field + " must reference a defined option/item");
    }

    private static void rejectUnknown(JsonNode node, Set<String> allowed, String path) {
        node.propertyNames().forEach(name -> {
            if (!allowed.contains(name)) throw new IllegalArgumentException(path + " contains unsupported field " + name);
        });
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isString() ? value.asString() : null;
    }

    private static String extractPromptText(JsonNode prompt) {
        StringBuilder text = new StringBuilder();
        for (JsonNode block : prompt.get("blocks")) {
            if (block.has("text") && block.get("text").isString()) text.append(block.get("text").asString()).append(' ');
            if (block.has("latex") && block.get("latex").isString()) text.append(block.get("latex").asString()).append(' ');
            if (block.has("rows") && block.get("rows").isArray()) {
                for (JsonNode row : block.get("rows")) {
                    for (JsonNode cell : row) {
                        if (cell.has("text") && cell.get("text").isString()) {
                            text.append(cell.get("text").asString()).append(' ');
                        }
                    }
                }
            }
        }
        return text.toString();
    }

    private static JsonNode emptyArray() {
        return MAPPER.createArrayNode();
    }

    private static JsonNode emptyObject() {
        return MAPPER.createObjectNode();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    public record ValidatedContent(
            JsonNode prompt,
            JsonNode options,
            JsonNode answerKey,
            JsonNode markingRules,
            String promptText,
            String promptHash
    ) {}
}
