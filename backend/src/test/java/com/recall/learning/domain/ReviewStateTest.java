package com.recall.learning.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReviewStateTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    @Test
    void firstCorrectGradeStartsAtStepOne() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.O, false, TODAY);

        assertThat(state.getStep()).isEqualTo(1);
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY.plusDays(3));
        assertThat(state.isLastConfidentWrong()).isFalse();
    }

    @Test
    void firstWrongGradeStartsAtStepZeroWithOneDay() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.X, true, TODAY);

        assertThat(state.getStep()).isZero();
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY.plusDays(1));
        assertThat(state.isLastConfidentWrong()).isTrue();
    }

    @Test
    void correctGradesClimbThroughIntervals() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.O, false, TODAY);
        int[] expectedDays = {7, 14, 30, 60, 60};
        int[] expectedSteps = {2, 3, 4, 5, 5};

        for (int i = 0; i < expectedDays.length; i++) {
            state.applyGrade(GradeResult.O, false, TODAY);
            assertThat(state.getStep()).isEqualTo(expectedSteps[i]);
            assertThat(state.getNextReviewDate()).isEqualTo(TODAY.plusDays(expectedDays[i]));
        }
    }

    @Test
    void wrongGradeResetsStepAndUpdatesConfidentWrong() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.O, false, TODAY);
        state.applyGrade(GradeResult.O, false, TODAY);

        state.applyGrade(GradeResult.X, true, TODAY);

        assertThat(state.getStep()).isZero();
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY.plusDays(1));
        assertThat(state.isLastConfidentWrong()).isTrue();

        state.applyGrade(GradeResult.O, false, TODAY);
        assertThat(state.isLastConfidentWrong()).isFalse();
    }

    @Test
    void pullForwardMovesEarlierDateAndKeepsStep() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.O, false, TODAY); // +3일

        boolean changed = state.pullForward(TODAY.plusDays(1));

        assertThat(changed).isTrue();
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY.plusDays(1));
        assertThat(state.getStep()).isEqualTo(1);
    }

    @Test
    void pullForwardDoesNotPostponeOrChangeSameDate() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.O, false, TODAY); // +3일

        assertThat(state.pullForward(TODAY.plusDays(3))).isFalse();
        assertThat(state.pullForward(TODAY.plusDays(10))).isFalse();
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY.plusDays(3));
    }

    @Test
    void pullForwardAtStepZeroKeepsStepZero() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.X, false, TODAY); // 단계 0, +1일

        assertThat(state.pullForward(TODAY)).isTrue();
        assertThat(state.getStep()).isZero();
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY);
        assertThat(state.pullForward(TODAY.plusDays(1))).isFalse();
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY);
    }

    @Test
    void pullForwardRejectsNull() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.O, false, TODAY);

        assertThatThrownBy(() -> state.pullForward(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void wrongGradeFromMaxStepResetsToOneDay() {
        ReviewState state = ReviewState.firstGrade(1L, 2L, GradeResult.O, false, TODAY);
        for (int i = 0; i < 5; i++) {
            state.applyGrade(GradeResult.O, false, TODAY);
        }
        assertThat(state.getStep()).isEqualTo(5);

        state.applyGrade(GradeResult.X, false, TODAY);

        assertThat(state.getStep()).isZero();
        assertThat(state.getNextReviewDate()).isEqualTo(TODAY.plusDays(1));
    }
}
