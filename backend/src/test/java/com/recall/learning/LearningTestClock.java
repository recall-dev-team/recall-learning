package com.recall.learning;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * learning 통합 테스트용 {@link Clock}입니다. 시각을 고정해 두고 바꿀 수 있으며, 두 가지 시험 장치가 있습니다.
 *
 * <ul>
 *   <li>{@link #armGate}: 스레드마다 처음 {@code instant()}를 부를 때 모든 스레드가 모일 때까지 기다리게 합니다.
 *       서비스가 읽기를 끝내고 쓰기로 넘어가는 지점(제출은 저장 직전의 Auditing, 채점은 채점 시각을 읽는 곳)에 걸려
 *       동시 요청이 실제로 겹치도록 보장합니다.</li>
 *   <li>{@link #failOnAuditUpdate}: 엔티티 UPDATE를 위한 Auditing이 시각을 읽을 때(커밋 시점의 flush) 예외를 던져
 *       채점 도중 오류를 만듭니다.</li>
 * </ul>
 */
public final class LearningTestClock extends Clock {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    public static final Instant DEFAULT_INSTANT = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, ZONE).toInstant();

    private static final long GATE_TIMEOUT_SECONDS = 20;

    private volatile Instant instant = DEFAULT_INSTANT;
    private volatile CyclicBarrier gate;
    private volatile boolean failOnAuditUpdate;
    private volatile Runnable onAuditUpdate;
    private final ThreadLocal<CyclicBarrier> passedGate = new ThreadLocal<>();

    public void set(Instant instant) {
        this.instant = instant;
    }

    public void reset() {
        this.instant = DEFAULT_INSTANT;
        this.gate = null;
        this.failOnAuditUpdate = false;
        this.onAuditUpdate = null;
    }

    public void armGate(int parties) {
        this.gate = new CyclicBarrier(parties);
    }

    public void failOnAuditUpdate() {
        this.failOnAuditUpdate = true;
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
        if (failOnAuditUpdate && StackWalker.getInstance()
                .walk(frames -> frames.anyMatch(f -> f.getMethodName().equals("touchForUpdate")))) {
            throw new IllegalStateException("시험용 오류: 커밋 시점 UPDATE 중");
        }
        Runnable hook = onAuditUpdate;
        if (hook != null && StackWalker.getInstance()
                .walk(frames -> frames.anyMatch(f -> f.getMethodName().equals("touchForUpdate")))) {
            synchronized (this) {
                if (onAuditUpdate == hook) {
                    onAuditUpdate = null;
                    hook.run();
                }
            }
        }
        return instant;
    }

    /** 엔티티 UPDATE를 위한 Auditing이 처음 시각을 읽을 때(커밋 시점의 flush 직전) 한 번만 실행할 동작을 건다. */
    public void runOnceBeforeAuditUpdate(Runnable hook) {
        this.onAuditUpdate = hook;
    }
}
