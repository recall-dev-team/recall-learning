package com.recall.learning.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReviewReasonTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    @Test
    void confidentWrongComesFirstEvenIfOverdue() {
        // X 채점: 다음 복습일은 채점일 + 1일
        ReviewState state = ReviewState.firstGrade(1L, 1L, GradeResult.X, true, TODAY.minusDays(3));
        assertThat(ReviewReason.of(state, TODAY)).isEqualTo(ReviewReason.CONFIDENT_WRONG);
    }

    @Test
    void pastDueIsOverdueAndTodayIsDueToday() {
        ReviewState overdue = ReviewState.firstGrade(1L, 1L, GradeResult.X, false, TODAY.minusDays(2));
        ReviewState dueToday = ReviewState.firstGrade(1L, 2L, GradeResult.X, false, TODAY.minusDays(1));
        assertThat(ReviewReason.of(overdue, TODAY)).isEqualTo(ReviewReason.OVERDUE);
        assertThat(ReviewReason.of(dueToday, TODAY)).isEqualTo(ReviewReason.DUE_TODAY);
    }
}
