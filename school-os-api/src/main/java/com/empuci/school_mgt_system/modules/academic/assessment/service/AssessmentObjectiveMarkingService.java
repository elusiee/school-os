package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentMarkingStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentMarkingOutcome;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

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
