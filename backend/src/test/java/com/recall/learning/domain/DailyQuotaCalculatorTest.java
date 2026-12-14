package com.recall.learning.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** 남은 일수와 권장량 계산 (docs/DOMAIN_RULES.md "공통", "개인 학습"). */
class DailyQuotaCalculatorTest {

    @Test
    void daysLeftCountsTodayButNotMeetingDay() {
        // 12/13에 12/16 모임이면 13·14·15일로 3
        assertThat(DailyQuotaCalculator.daysLeft(LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 16))).isEqualTo(3);
        assertThat(DailyQuotaCalculator.daysLeft(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16))).isZero();
        assertThat(DailyQuotaCalculator.daysLeft(LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 16))).isEqualTo(-1);
    }

    @Test
    void recommendedTodayRoundsUp() {
        assertThat(DailyQuotaCalculator.recommendedToday(10, 3)).isEqualTo(4);
        assertThat(DailyQuotaCalculator.recommendedToday(9, 3)).isEqualTo(3);
        assertThat(DailyQuotaCalculator.recommendedToday(1, 5)).isEqualTo(1);
        assertThat(DailyQuotaCalculator.recommendedToday(0, 3)).isZero();
    }

    @Test
    void noRecommendationOnOrAfterMeetingDay() {
        assertThat(DailyQuotaCalculator.recommendedToday(10, 0)).isNull();
        assertThat(DailyQuotaCalculator.recommendedToday(10, -2)).isNull();
    }
}
