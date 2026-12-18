package com.recall.study.application;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 스터디 가입 요청을 계정마다 분당 {@code capacity}회로 제한한다. 초대 코드를 무작위로 대입하는 시도를 늦추기 위해서다.
 * 토큰 버킷이라 한도를 다 쓰면 {@code 60 / capacity}초마다 한 번씩 기회가 돌아온다.
 * 상태는 이 서버의 메모리에만 있고, 마지막 요청 뒤 2분이 지난 계정은 정리한다.
 */
@Component
public class StudyJoinRateLimiter {
    private static final long MINUTE = TimeUnit.MINUTES.toNanos(1);
    private final ConcurrentHashMap<Long, State> users = new ConcurrentHashMap<>();
    private final TimeMeter timer;
    private final Bandwidth limit;

    @Autowired
    public StudyJoinRateLimiter(@Value("${join.per-minute:5}") int capacity) {
        this(capacity, TimeMeter.SYSTEM_NANOTIME);
    }

    public StudyJoinRateLimiter(int capacity, TimeMeter timer) {
        this.timer = timer;
        this.limit = Bandwidth.builder().capacity(capacity).refillGreedy(capacity, Duration.ofMinutes(1)).build();
    }

    /** 허용하면 0, 거절하면 올림한 대기 초를 반환한다. 같은 사용자의 검사와 제거는 원자적으로 수행한다. */
    public long retryAfterSeconds(long user) {
        long[] wait = {0};
        users.compute(user, (key, existing) -> {
            var state = existing == null ? new State() : existing;
            state.last = timer.currentTimeNanos();
            var probe = state.bucket.tryConsumeAndReturnRemaining(1);
            if (!probe.isConsumed()) wait[0] = probe.getNanosToWaitForRefill();
            return state;
        });
        return Math.ceilDiv(wait[0], 1_000_000_000L);
    }

    @Scheduled(fixedDelay = 60000)
    public void sweep() {
        users.forEach((id, ignored) -> users.computeIfPresent(id, (key, state) ->
                timer.currentTimeNanos() - state.last >= 2 * MINUTE ? null : state));
    }

    /** 제한 상태를 들고 있는 계정 수. 정리 동작을 테스트에서 확인할 때 씁니다. */
    int trackedUsers() {
        return users.size();
    }

    private class State {
        long last;
        final Bucket bucket = Bucket.builder().withCustomTimePrecision(timer).addLimit(limit).build();
    }

    @Configuration
    @EnableScheduling
    static class Scheduling {}
}
