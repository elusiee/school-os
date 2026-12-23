package com.empuci.school_mgt_system.modules.academic.questionbank.service;

import com.empuci.school_mgt_system.modules.academic.questionbank.dto.QuestionUpsertRequest;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestionBankContentValidatorTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final UUID SUBJECT_ID = UUID.fromString("8cc37d55-0db9-4c3e-80f2-4c4a0fa48301");
    private static final UUID OPTION_A = UUID.fromString("991b2c7d-836c-41d8-9732-9cdf1604d8c0");
    private static final UUID OPTION_B = UUID.fromString("3aa6413e-d3c9-4b9d-9e73-17632e4653be");
    private final QuestionBankContentValidator validator = new QuestionBankContentValidator();

    @Test
    void acceptsAllNineQuestionTypesWithTheirTypeSpecificAnswerShapes() {
        for (QuestionType type : QuestionType.values()) {
            String prompt = type == QuestionType.FILL_IN_THE_BLANK
                    ? "The answer is {{991b2c7d-836c-41d8-9732-9cdf1604d8c0}}"
                    : "Question";
            assertDoesNotThrow(() -> validator.validate(request(type, prompt(prompt), options(type),
                    answerKey(type), markingRules(type))));
        }
    }

    @Test
    void rejectsUnknownRichTextFieldsAndUnsafeLatexCommands() {
        JsonNode unknownField = json("""
                {"format":"assessment-richtext-v1","blocks":[{"type":"paragraph","text":"Hi","html":"<script>"}]}
                """);
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.SHORT_ANSWER, unknownField, emptyArray(),
                        json("{\"acceptedAnswers\":[\"yes\"]}"), emptyObject())));

        JsonNode unsafeLatex = json("""
                {"format":"assessment-richtext-v1","blocks":[{"type":"equation","latex":"\\\\htmlData{onload=alert(1)}{x}"}]}
                """);
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.NUMERICAL, unsafeLatex, emptyArray(),
                        json("{\"value\":1,\"tolerance\":0}"), emptyObject())));
    }

    @Test
    void rejectsInvalidAnswerReferencesAndIncompleteMatchingMaps() {
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.SINGLE_CHOICE, prompt("Q"), options(QuestionType.SINGLE_CHOICE),
                        json("{\"correctOptionId\":\"00000000-0000-0000-0000-000000000001\"}"), emptyObject())));

        JsonNode matchingOptions = json("""
                {"leftItems":[{"id":"991b2c7d-836c-41d8-9732-9cdf1604d8c0","text":"A"},
                               {"id":"3aa6413e-d3c9-4b9d-9e73-17632e4653be","text":"B"}],
                 "rightItems":[{"id":"03c1df93-434a-4f5c-b7f5-ea1c9a2c6fc0","text":"1"},
                                {"id":"b4b17ecf-08bf-45cd-8ac2-d55ae9fc938d","text":"2"}]}
                """);
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.MATCHING, prompt("Q"), matchingOptions,
                        json("""
                                {"pairs":[{"leftId":"991b2c7d-836c-41d8-9732-9cdf1604d8c0",
                                           "rightId":"03c1df93-434a-4f5c-b7f5-ea1c9a2c6fc0"}]}
                                """), emptyObject())));
    }

    @Test
    void requiresFillBlankMarkersAndBoundsEssayRubricMarks() {
        JsonNode blankKey = json("""
                {"blanks":[{"id":"991b2c7d-836c-41d8-9732-9cdf1604d8c0","acceptedAnswers":["42"]}]}
                """);
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.FILL_IN_THE_BLANK, prompt("The answer is ___"),
                        emptyArray(), blankKey, emptyObject())));

        JsonNode rubric = json("""
                {"rubric":[{"name":"Analysis","maxMarks":7},{"name":"Evidence","maxMarks":5}]}
                """);
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.ESSAY, prompt("Explain"), emptyArray(),
                        null, rubric)));
    }

    @Test
    void rejectsNegativeToleranceAndNegativeMarkingAboveMaximum() {
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.NUMERICAL, prompt("Calculate"), emptyArray(),
                        json("{\"value\":4,\"tolerance\":-1}"), emptyObject())));

        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(QuestionType.TRUE_FALSE, prompt("True?"), emptyArray(),
                        json("{\"value\":true}"), json("{\"negativeMarking\":6}"))));
    }

    @Test
    void acceptsExplicitPartialCreditAwardsAndRejectsBooleanOrUnsupportedRules() {
        JsonNode partial = json("""
                {"partialCredit":{
                  "enabled":true,
                  "awards":[
                    {"answer":{"optionIds":["991b2c7d-836c-41d8-9732-9cdf1604d8c0"]},"marks":2.50}
                  ]
                }}
                """);
        assertDoesNotThrow(() -> validator.validate(request(
                QuestionType.MULTIPLE_CHOICE,
                prompt("Select"),
                options(QuestionType.MULTIPLE_CHOICE),
                json("{\"correctOptionIds\":[\"991b2c7d-836c-41d8-9732-9cdf1604d8c0\",\"3aa6413e-d3c9-4b9d-9e73-17632e4653be\"]}"),
                partial)));

        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(
                        QuestionType.TRUE_FALSE,
                        prompt("True?"),
                        emptyArray(),
                        json("{\"value\":true}"),
                        json("{\"partialCredit\":{\"enabled\":true,\"awards\":[]}}"))));
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(request(
                        QuestionType.MULTIPLE_CHOICE,
                        prompt("Select"),
                        options(QuestionType.MULTIPLE_CHOICE),
                        json("{\"correctOptionIds\":[\"991b2c7d-836c-41d8-9732-9cdf1604d8c0\",\"3aa6413e-b73b-4eab-9c44-327a9817761a\"]}"),
                        json("{\"partialCredit\":true}"))));
    }

    @Test
    void rejectsMarksThatWouldBeRoundedOrOverflowTheDatabaseColumn() {
        QuestionUpsertRequest fractionalMarks = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, new BigDecimal("1.001"),
                null, prompt("True?"), emptyArray(), json("{\"value\":true}"), emptyObject(),
                Set.of(), Set.of(), null, null, null, false);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(fractionalMarks));

        QuestionUpsertRequest tooLarge = new QuestionUpsertRequest(
                QuestionType.TRUE_FALSE, SUBJECT_ID, null, new BigDecimal("1000000.00"),
                null, prompt("True?"), emptyArray(), json("{\"value\":true}"), emptyObject(),
                Set.of(), Set.of(), null, null, null, false);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(tooLarge));
    }

    private static QuestionUpsertRequest request(
            QuestionType type, JsonNode prompt, JsonNode options, JsonNode answerKey, JsonNode rules) {
        return new QuestionUpsertRequest(type, SUBJECT_ID, null, new BigDecimal("5.00"),
                null, prompt, options, answerKey, rules, Set.of(), Set.of(), null, null, null, false);
    }

    private static JsonNode prompt(String text) {
        return json("{\"format\":\"assessment-richtext-v1\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\""
                + text.replace("\"", "\\\"") + "\"}]}");
    }

    private static JsonNode options(QuestionType type) {
        return switch (type) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE -> json("""
                    [{"id":"991b2c7d-836c-41d8-9732-9cdf1604d8c0","text":"A"},
                     {"id":"3aa6413e-d3c9-4b9d-9e73-17632e4653be","text":"B"}]
                    """);
            case MATCHING -> json("""
                    {"leftItems":[{"id":"991b2c7d-836c-41d8-9732-9cdf1604d8c0","text":"A"},
                                   {"id":"3aa6413e-d3c9-4b9d-9e73-17632e4653be","text":"B"}],
                     "rightItems":[{"id":"03c1df93-434a-4f5c-b7f5-ea1c9a2c6fc0","text":"1"},
                                    {"id":"b4b17ecf-08bf-45cd-8ac2-d55ae9fc938d","text":"2"}]}
                    """);
            case ORDERING -> json("""
                    {"items":[{"id":"991b2c7d-836c-41d8-9732-9cdf1604d8c0","text":"First"},
                              {"id":"3aa6413e-d3c9-4b9d-9e73-17632e4653be","text":"Second"}]}
                    """);
            default -> emptyArray();
        };
    }

    private static JsonNode answerKey(QuestionType type) {
        return switch (type) {
            case SINGLE_CHOICE -> json("{\"correctOptionId\":\"" + OPTION_A + "\"}");
            case MULTIPLE_CHOICE -> json("{\"correctOptionIds\":[\"" + OPTION_A + "\"]}");
            case TRUE_FALSE -> json("{\"value\":true}");
            case SHORT_ANSWER -> json("{\"acceptedAnswers\":[\"yes\"],\"caseSensitive\":false}");
            case ESSAY -> null;
            case FILL_IN_THE_BLANK -> json("""
                    {"blanks":[{"id":"991b2c7d-836c-41d8-9732-9cdf1604d8c0","acceptedAnswers":["42"]}]}
                    """);
            case MATCHING -> json("""
                    {"pairs":[{"leftId":"991b2c7d-836c-41d8-9732-9cdf1604d8c0","rightId":"03c1df93-434a-4f5c-b7f5-ea1c9a2c6fc0"},
                              {"leftId":"3aa6413e-d3c9-4b9d-9e73-17632e4653be","rightId":"b4b17ecf-08bf-45cd-8ac2-d55ae9fc938d"}]}
                    """);
            case ORDERING -> json("{\"correctOrder\":[\"" + OPTION_A + "\",\"" + OPTION_B + "\"]}");
            case NUMERICAL -> json("{\"value\":12.5,\"tolerance\":0.1,\"unit\":\"cm\"}");
        };
    }

    private static JsonNode markingRules(QuestionType type) {
        return type == QuestionType.ESSAY
                ? json("{\"rubric\":[{\"name\":\"Reasoning\",\"maxMarks\":3},{\"name\":\"Conclusion\",\"maxMarks\":2}]}")
                : emptyObject();
    }

    private static JsonNode emptyArray() {
        return MAPPER.createArrayNode();
    }

    private static JsonNode emptyObject() {
        return MAPPER.createObjectNode();
    }

    private static JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }
}
