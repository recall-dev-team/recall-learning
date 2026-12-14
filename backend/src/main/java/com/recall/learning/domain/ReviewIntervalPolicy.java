package com.recall.learning.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * 복습 간격 규칙. 단계(step) 1~5의 간격은 3, 7, 14, 30, 60일이고, X(오답)는 단계 0으로 돌아가 1일 뒤입니다.
 *
 * <p>가정(명세에 없음): 이미 최대 단계(5)에서 또 O이면 단계 5와 60일 간격을 유지합니다.
 */
public final class ReviewIntervalPolicy {

    public static final int MAX_STEP = 5;

    // 인덱스 = 단계. 0단계(오답 초기화)는 1일.
    private static final int[] INTERVAL_DAYS = {1, 3, 7, 14, 30, 60};

    private ReviewIntervalPolicy() {
    }

    /** 채점 결과를 반영한 다음 단계. O는 1 오르되 최대 5, X는 0. */
    public static int nextStep(int currentStep, GradeResult result) {
        Objects.requireNonNull(result);
        if (result == GradeResult.X) {
            return 0;
        }
        return Math.min(currentStep + 1, MAX_STEP);
    }

    /** 단계별 복습 간격(일). 범위 밖 단계는 예외입니다. */
    public static int intervalDays(int step) {
        if (step < 0 || step > MAX_STEP) {
            throw new IllegalArgumentException("step은 0~" + MAX_STEP + "이어야 합니다: " + step);
        }
        return INTERVAL_DAYS[step];
    }

    /** 채점일과 단계로 구한 다음 복습일. */
    public static LocalDate nextReviewDate(LocalDate gradedDate, int step) {
        return gradedDate.plusDays(intervalDays(step));
    }
}
