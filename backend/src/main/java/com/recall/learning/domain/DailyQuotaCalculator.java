package com.recall.learning.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * 오늘의 학습 권장량 계산입니다 (docs/DOMAIN_RULES.md "공통"의 남은 일수, "개인 학습"의 권장량).
 *
 * <p>권장량은 오늘 아침 기준 남은 수({@code startRemaining})로 나누므로, 오늘 문제를 풀어도 하루 동안 바뀌지 않습니다.
 */
public final class DailyQuotaCalculator {

    private DailyQuotaCalculator() {
    }

    /** 모임일 − 오늘. 오늘은 포함하고 모임 당일은 뺀 날 수이며, 0 이하이면 모임 당일이거나 지난 것입니다. */
    public static long daysLeft(LocalDate today, LocalDate meetingDate) {
        return ChronoUnit.DAYS.between(today, meetingDate);
    }

    /** 올림(startRemaining ÷ daysLeft). {@code daysLeft}가 0 이하이면 권장량이 없어 null입니다. */
    public static Integer recommendedToday(int startRemaining, long daysLeft) {
        if (daysLeft <= 0) {
            return null;
        }
        return (int) ((startRemaining + daysLeft - 1) / daysLeft);
    }
}
