package com.recall.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAccessor;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.auditing.DateTimeProvider;

/**
 * JPA Auditing 시각이 주입된 {@link Clock}의 시간대(Asia/Seoul) 기준으로 만들어지는지 확인합니다.
 */
class JpaAuditingConfigTest {

    @Test
    void auditingTimeUsesInjectedSeoulClock() {
        // UTC 2026-12-10 15:30 = 한국 시간 2026-12-11 00:30 (자정이 지나 날짜가 바뀌는 시각)
        Clock clock = Clock.fixed(Instant.parse("2026-12-10T15:30:00Z"), ZoneId.of("Asia/Seoul"));
        DateTimeProvider provider = new JpaAuditingConfig().auditingDateTimeProvider(clock);

        Optional<TemporalAccessor> now = provider.getNow();

        assertThat(now).contains(LocalDateTime.of(2026, 12, 11, 0, 30));
    }
}
