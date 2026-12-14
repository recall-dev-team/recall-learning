package com.recall.learning.domain;

import java.time.LocalDate;

/**
 * 오늘의 학습 복습 목록에서 그 문제가 나온 이유입니다 (docs/API_SPEC.md "GET /api/learning/today").
 *
 * <p>확신 오답이 가장 먼저이고, 아니면 예정일이 지났는지(OVERDUE) 오늘인지(DUE_TODAY)로 나눕니다.
 */
public enum ReviewReason {
    /** 마지막 채점이 확신 오답(확신했는데 X). */
    CONFIDENT_WRONG,
    /** 복습 예정일이 오늘보다 앞. */
    OVERDUE,
    /** 복습 예정일이 오늘. */
    DUE_TODAY;

    public static ReviewReason of(ReviewState state, LocalDate today) {
        if (state.isLastConfidentWrong()) {
            return CONFIDENT_WRONG;
        }
        return state.getNextReviewDate().isBefore(today) ? OVERDUE : DUE_TODAY;
    }
}
