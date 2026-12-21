package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentMarkingStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssessmentObjectiveMarkingServiceTest {

    private static final BigDecimal MAXIMUM = new BigDecimal("5.00");
    private final AssessmentObjectiveMarkingService service = new AssessmentObjectiveMarkingService();

    @Test
    void singleChoiceAwardsFullMarksOnlyForTheCorrectOption() {
        UUID correct = UUID.randomUUID();

        assertThat(service.scoreSingleChoice(MAXIMUM, correct, correct).awardedMarks())
                .isEqualByComparingTo("5.00");
        assertThat(service.scoreSingleChoice(MAXIMUM, correct, UUID.randomUUID()).awardedMarks())
                .isEqualByComparingTo("0.00");
        assertThat(service.scoreSingleChoice(MAXIMUM, correct, null).awardedMarks())
                .isEqualByComparingTo("0.00");
    }

    @Test
    void trueFalseAwardsFullMarksForAnExactBooleanMatch() {
        assertThat(service.scoreTrueFalse(MAXIMUM, true, true).awardedMarks())
                .isEqualByComparingTo("5.00");
        assertThat(service.scoreTrueFalse(MAXIMUM, true, false).awardedMarks())
                .isEqualByComparingTo("0.00");
        assertThat(service.scoreTrueFalse(MAXIMUM, true, null).awardedMarks())
                .isEqualByComparingTo("0.00");
    }

    @Test
    void numericalAnswersUseAnInclusiveTolerance() {
        assertThat(service.scoreNumerical(
                MAXIMUM, new BigDecimal("12.5"), new BigDecimal("0.1"), "cm",
                new BigDecimal("12.6"), "cm")
                .awardedMarks()).isEqualByComparingTo("5.00");
        assertThat(service.scoreNumerical(
                MAXIMUM, new BigDecimal("12.5"), new BigDecimal("0.1"), "cm",
                new BigDecimal("12.6001"), "cm")
                .awardedMarks()).isEqualByComparingTo("0.00");
        assertThat(service.scoreNumerical(
                MAXIMUM, new BigDecimal("12.5"), BigDecimal.ZERO, "cm", new BigDecimal("12.5"), "m")
                .awardedMarks()).isEqualByComparingTo("0.00");
        assertThat(service.scoreNumerical(
                MAXIMUM, new BigDecimal("12.5"), BigDecimal.ZERO, null, null, null)
                .awardedMarks()).isEqualByComparingTo("0.00");
    }

    @Test
    void shortAnswersTrimWhitespaceAndHonorCaseSensitivity() {
        assertThat(service.scoreShortAnswer(MAXIMUM, List.of("Tehran"), false, false, " tehran ")
                .awardedMarks()).isEqualByComparingTo("5.00");
        assertThat(service.scoreShortAnswer(MAXIMUM, List.of("Tehran"), true, false, "tehran")
                .awardedMarks()).isEqualByComparingTo("0.00");
    }

    @Test
    void configuredManualReviewDoesNotProduceAProvisionalZero() {
        var outcome = service.scoreShortAnswer(MAXIMUM, List.of("accepted"), false, true, "different");

        assertThat(outcome.status()).isEqualTo(AssessmentMarkingStatus.MANUAL_REVIEW_REQUIRED);
        assertThat(outcome.awardedMarks()).isNull();
        assertThat(outcome.maximumMarks()).isEqualByComparingTo("5.00");
    }

    @Test
    void rejectsInvalidMaximumMarksToleranceAndAcceptedAnswers() {
        assertThatThrownBy(() -> service.scoreTrueFalse(BigDecimal.ZERO, true, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.scoreNumerical(
                MAXIMUM, BigDecimal.ONE, new BigDecimal("-0.1"), null, BigDecimal.ONE, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.scoreShortAnswer(MAXIMUM, List.of(), false, false, "answer"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
