package com.recall.meeting;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * meeting 통합 테스트용 고정 {@link Clock}입니다. 오늘은 기본 2026-12-13(한국 시간)입니다.
 *
 * <p>{@link #armGate}를 걸면 스레드마다 처음 {@code instant()}를 부를 때 모든 스레드가 모일 때까지 기다립니다. 모임 서비스는
 * 모임을 읽은 뒤 날짜를 확인할 때 처음 시각을 읽으므로, 두 요청이 모두 읽기를 끝낸 다음 쓰기를 시작하게 됩니다.
 */
public final class MeetingTestClock extends Clock {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    public static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final Instant DEFAULT_INSTANT = ZonedDateTime.of(TODAY.atTime(10, 0), ZONE).toInstant();
    private static final long GATE_TIMEOUT_SECONDS = 20;

    private volatile Instant instant = DEFAULT_INSTANT;
    private volatile CyclicBarrier gate;
    private final ThreadLocal<CyclicBarrier> passedGate = new ThreadLocal<>();

    public void setToday(LocalDate today) {
        this.instant = ZonedDateTime.of(today.atTime(10, 0), ZONE).toInstant();
    }

    public void reset() {
        this.instant = DEFAULT_INSTANT;
        this.gate = null;
    }

    public void armGate(int parties) {
        this.gate = new CyclicBarrier(parties);
    }

    @Override
    public ZoneId getZone() {
        return ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Instant instant() {
        CyclicBarrier barrier = gate;
        if (barrier != null && passedGate.get() != barrier) {
            passedGate.set(barrier);
            try {
                barrier.await(GATE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException | BrokenBarrierException | TimeoutException e) {
                throw new IllegalStateException("동시 시작 지점에서 다른 스레드를 기다리지 못했습니다", e);
            }
        }
        return instant;
    }
}
