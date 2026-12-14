package com.recall.learning.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReviewIntervalPolicyTest {

    @ParameterizedTest
    @CsvSource({"0,1", "1,3", "2,7", "3,14", "4,30", "5,60"})
    void intervalDaysByStep(int step, int days) {
        assertThat(ReviewIntervalPolicy.intervalDays(step)).isEqualTo(days);
    }

    @Test
    void intervalDaysRejectsOutOfRangeStep() {
        assertThatThrownBy(() -> ReviewIntervalPolicy.intervalDays(-1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReviewIntervalPolicy.intervalDays(6))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void correctAnswerRaisesStepByOne() {
        assertThat(ReviewIntervalPolicy.nextStep(0, GradeResult.O)).isEqualTo(1);
        assertThat(ReviewIntervalPolicy.nextStep(3, GradeResult.O)).isEqualTo(4);
    }

    @Test
    void correctAnswerAtMaxStepStays() {
        assertThat(ReviewIntervalPolicy.nextStep(5, GradeResult.O)).isEqualTo(5);
    }

    @Test
    void wrongAnswerResetsStep() {
        assertThat(ReviewIntervalPolicy.nextStep(4, GradeResult.X)).isZero();
    }

    @Test
    void nextReviewDateAddsInterval() {
        LocalDate graded = LocalDate.of(2026, 12, 13);

        assertThat(ReviewIntervalPolicy.nextReviewDate(graded, 1)).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(ReviewIntervalPolicy.nextReviewDate(graded, 0)).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(ReviewIntervalPolicy.nextReviewDate(graded, 5)).isEqualTo(LocalDate.of(2027, 2, 11));
    }

    @Test
    void nextStepRejectsNullResult() {
        assertThatThrownBy(() -> ReviewIntervalPolicy.nextStep(1, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void wrongAnswerAtStepZeroStaysAtZero() {
        assertThat(ReviewIntervalPolicy.nextStep(0, GradeResult.X)).isZero();
    }

    @Test
    void wrongAnswerFromMaxStepResetsToZero() {
        assertThat(ReviewIntervalPolicy.nextStep(5, GradeResult.X)).isZero();
    }
}
