package com.recall.global.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 서비스 기준 시간대(Asia/Seoul)의 {@link Clock}을 제공합니다.
 *
 * <p>오늘 날짜는 {@code LocalDate.now()}를 직접 부르지 않고 이 {@code Clock}을 주입받아 구합니다.
 * 테스트에서는 고정된 {@code Clock}으로 바꿔 자정 전후를 확인합니다 (docs/API_SPEC.md "공통", docs/CONVENTIONS.md "공통 규칙").
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    public static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.system(SERVICE_ZONE);
    }
}
