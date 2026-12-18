package com.recall.study.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.bucket4j.TimeMeter;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** 가입 요청 제한의 한도, 회복, 계정 분리, 정리를 고정된 시계로 확인합니다. */
class StudyJoinRateLimiterTest {

    private final FakeTimer timer = new FakeTimer();
    private final StudyJoinRateLimiter limiter = new StudyJoinRateLimiter(5, timer);

    @Test
    void allowsFiveRequestsThenAsksToWaitTwelveSeconds() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.retryAfterSeconds(1L)).isZero();
        }

        assertThat(limiter.retryAfterSeconds(1L)).isEqualTo(12);
    }

    @Test
    void givesOneChanceBackAfterTwelveSeconds() {
        exhaust(1L);

        timer.advanceSeconds(11);
        assertThat(limiter.retryAfterSeconds(1L)).isEqualTo(1);

        timer.advanceSeconds(1);
        assertThat(limiter.retryAfterSeconds(1L)).isZero();
        assertThat(limiter.retryAfterSeconds(1L)).isPositive();
    }

    /** 고정 구간 방식이라면 59초와 61초 사이에 10번이 통과합니다. 토큰 버킷은 경계와 상관없이 5번 뒤에 막습니다. */
    @Test
    void doesNotResetAtMinuteBoundary() {
        timer.advanceSeconds(59);
        exhaust(1L);

        timer.advanceSeconds(2);
        assertThat(limiter.retryAfterSeconds(1L)).isPositive();
    }

    @Test
    void limitsEachAccountSeparately() {
        exhaust(1L);

        assertThat(limiter.retryAfterSeconds(1L)).isPositive();
        assertThat(limiter.retryAfterSeconds(2L)).isZero();
    }

    @Test
    void sweepRemovesAccountsIdleForTwoMinutes() {
        limiter.retryAfterSeconds(1L);
        timer.advanceSeconds(60);
        limiter.retryAfterSeconds(2L);

        timer.advanceSeconds(59);
        limiter.sweep();
        assertThat(limiter.trackedUsers()).isEqualTo(2);

        timer.advanceSeconds(1);
        limiter.sweep();
        assertThat(limiter.trackedUsers()).isEqualTo(1);
    }

    private void exhaust(long userId) {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.retryAfterSeconds(userId)).isZero();
        }
    }

    private static final class FakeTimer implements TimeMeter {
        private long nanos;

        void advanceSeconds(long seconds) {
            nanos += TimeUnit.SECONDS.toNanos(seconds);
        }

        @Override
        public long currentTimeNanos() {
            return nanos;
        }

        @Override
        public boolean isWallClockBased() {
            return false;
        }
    }
}
