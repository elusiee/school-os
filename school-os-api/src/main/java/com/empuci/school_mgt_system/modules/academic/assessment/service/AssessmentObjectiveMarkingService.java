package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentMarkingStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentMarkingOutcome;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

@Service
public class AssessmentObjectiveMarkingService {

    private static final BigDecimal MAX_MARKS = new BigDecimal("999999.99");
    private static final BigDecimal ZERO_MARKS = new BigDecimal("0.00");

    public AssessmentMarkingOutcome scoreSingleChoice(
            BigDecimal maximumMarks, UUID correctOptionId, UUID submittedOptionId) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        if (correctOptionId == null) {
            throw new IllegalArgumentException("The correct option is required.");
        }
        return autoMarked(maximum, correctOptionId.equals(submittedOptionId));
    }

    public AssessmentMarkingOutcome scoreTrueFalse(
            BigDecimal maximumMarks, boolean correctValue, Boolean submittedValue) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        return autoMarked(maximum, submittedValue != null && correctValue == submittedValue);
    }

    public AssessmentMarkingOutcome scoreNumerical(
            BigDecimal maximumMarks,
            BigDecimal correctValue,
            BigDecimal tolerance,
            String requiredUnit,
            BigDecimal submittedValue,
            String submittedUnit) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        if (correctValue == null || tolerance == null || tolerance.signum() < 0) {
            throw new IllegalArgumentException("A correct value and non-negative tolerance are required.");
        }
        boolean correct = submittedValue != null
                && submittedValue.subtract(correctValue).abs().compareTo(tolerance) <= 0
                && unitMatches(requiredUnit, submittedUnit);
        return autoMarked(maximum, correct);
    }

    public AssessmentMarkingOutcome scoreShortAnswer(
            BigDecimal maximumMarks,
            List<String> acceptedAnswers,
            boolean caseSensitive,
            boolean manualReview,
            String submittedAnswer) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        if (manualReview) {
            return manualReviewRequired(maximum);
        }
        if (acceptedAnswers == null || acceptedAnswers.isEmpty()
                || acceptedAnswers.stream().anyMatch(answer -> answer == null || answer.isBlank())) {
            throw new IllegalArgumentException("At least one non-empty accepted answer is required.");
        }
        boolean correct = submittedAnswer != null && acceptedAnswers.stream()
                .anyMatch(answer -> matches(answer, submittedAnswer, caseSensitive));
        return autoMarked(maximum, correct);
    }

    public AssessmentMarkingOutcome scoreMultipleChoice(
            BigDecimal maximumMarks,
            JsonNode key,
            JsonNode markingRules,
            JsonNode submittedAnswer) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        Set<String> correct = stringArray(key == null ? null : key.path("correctOptionIds"));
        Set<String> submitted = stringArray(submittedAnswer == null ? null : submittedAnswer.path("optionIds"));
        if (!correct.isEmpty() && correct.equals(submitted)) {
            return autoMarked(maximum, true);
        }
        return explicitPartialOrZero(maximum, "MULTIPLE_CHOICE", markingRules, submittedAnswer);
    }

    public AssessmentMarkingOutcome scoreMatching(
            BigDecimal maximumMarks,
            JsonNode key,
            JsonNode markingRules,
            JsonNode submittedAnswer) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        Set<String> keyPairs = matchingPairs(key == null ? null : key.path("pairs"));
        Set<String> submittedPairs = matchingPairs(submittedAnswer == null ? null : submittedAnswer.path("pairs"));
        if (!keyPairs.isEmpty() && keyPairs.equals(submittedPairs)) {
            return autoMarked(maximum, true);
        }
        return explicitPartialOrZero(maximum, "MATCHING", markingRules, submittedAnswer);
    }

    public AssessmentMarkingOutcome scoreOrdering(
            BigDecimal maximumMarks,
            JsonNode key,
            JsonNode markingRules,
            JsonNode submittedAnswer) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        String correct = stringSequence(key == null ? null : key.path("correctOrder"));
        String submitted = stringSequence(submittedAnswer == null ? null : submittedAnswer.path("order"));
        if (!correct.isEmpty() && correct.equals(submitted)) {
            return autoMarked(maximum, true);
        }
        return explicitPartialOrZero(maximum, "ORDERING", markingRules, submittedAnswer);
    }

    private AssessmentMarkingOutcome explicitPartialOrZero(
            BigDecimal maximum,
            String questionType,
            JsonNode markingRules,
            JsonNode submittedAnswer) {
        JsonNode partial = markingRules == null ? null : markingRules.path("partialCredit");
        if (partial == null || !partial.isObject()
                || !partial.path("enabled").asBoolean(false)) {
            return new AssessmentMarkingOutcome(
                    AssessmentMarkingStatus.AUTO_MARKED, ZERO_MARKS, maximum);
        }
        JsonNode awards = partial.path("awards");
        if (!awards.isArray()) {
            return new AssessmentMarkingOutcome(
                    AssessmentMarkingStatus.AUTO_MARKED, ZERO_MARKS, maximum);
        }
        String submitted = canonicalAnswer(questionType, submittedAnswer);
        for (JsonNode award : awards) {
            if (!award.isObject()) continue;
            String awardAnswer = canonicalAnswer(questionType, award.path("answer"));
            if (submitted.equals(awardAnswer)
                    && award.path("marks").isNumber()) {
                BigDecimal awarded = award.path("marks").decimalValue().setScale(2);
                if (awarded.signum() > 0 && awarded.compareTo(maximum) < 0) {
                    return new AssessmentMarkingOutcome(
                            AssessmentMarkingStatus.AUTO_MARKED, awarded, maximum);
                }
            }
        }
        return new AssessmentMarkingOutcome(
                AssessmentMarkingStatus.AUTO_MARKED, ZERO_MARKS, maximum);
    }

    private static Set<String> stringArray(JsonNode array) {
        if (array == null || !array.isArray()) return Set.of();
        Set<String> values = new HashSet<>();
        array.forEach(value -> {
            if (value.isString()) values.add(value.asString());
        });
        return values;
    }

    private static Set<String> matchingPairs(JsonNode pairs) {
        if (pairs == null || !pairs.isArray()) return Set.of();
        Set<String> values = new HashSet<>();
        pairs.forEach(pair -> {
            if (pair.isObject() && pair.path("leftId").isString()
                    && pair.path("rightId").isString()) {
                values.add(pair.path("leftId").asString() + "|" + pair.path("rightId").asString());
            }
        });
        return values;
    }

    private static String stringSequence(JsonNode sequence) {
        if (sequence == null || !sequence.isArray()) return "";
        List<String> values = new ArrayList<>();
        sequence.forEach(value -> {
            if (value.isString()) values.add(value.asString());
        });
        return String.join("|", values);
    }

    private static String canonicalAnswer(String questionType, JsonNode answer) {
        if (answer == null) return "";
        return switch (questionType) {
            case "MULTIPLE_CHOICE" -> String.join("|",
                    stringArray(answer.path("optionIds")).stream().sorted().toList());
            case "MATCHING" -> String.join("|",
                    matchingPairs(answer.path("pairs")).stream().sorted().toList());
            case "ORDERING" -> stringSequence(answer.path("order"));
            default -> "";
        };
    }

    public AssessmentMarkingOutcome manualReviewRequired(BigDecimal maximumMarks) {
        BigDecimal maximum = validatedMaximum(maximumMarks);
        return new AssessmentMarkingOutcome(AssessmentMarkingStatus.MANUAL_REVIEW_REQUIRED, null, maximum);
    }

    private static AssessmentMarkingOutcome autoMarked(BigDecimal maximum, boolean correct) {
        return new AssessmentMarkingOutcome(
                AssessmentMarkingStatus.AUTO_MARKED,
                correct ? maximum : ZERO_MARKS,
                maximum);
    }

    private static BigDecimal validatedMaximum(BigDecimal maximumMarks) {
        if (maximumMarks == null
                || maximumMarks.signum() <= 0
                || maximumMarks.scale() > 2
                || maximumMarks.compareTo(MAX_MARKS) > 0) {
            throw new IllegalArgumentException("Maximum marks must be between 0.01 and 999999.99.");
        }
        return maximumMarks.setScale(2);
    }

    private static boolean matches(String accepted, String submitted, boolean caseSensitive) {
        String normalizedAccepted = accepted.trim();
        String normalizedSubmitted = submitted.trim();
        return caseSensitive
                ? normalizedAccepted.equals(normalizedSubmitted)
                : normalizedAccepted.toLowerCase(Locale.ROOT)
                        .equals(normalizedSubmitted.toLowerCase(Locale.ROOT));
    }

    private static boolean unitMatches(String requiredUnit, String submittedUnit) {
        return requiredUnit == null || requiredUnit.isBlank()
                || submittedUnit != null && requiredUnit.trim().equals(submittedUnit.trim());
    }
}
