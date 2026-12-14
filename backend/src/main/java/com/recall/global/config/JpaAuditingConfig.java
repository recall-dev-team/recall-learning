package com.recall.global.config;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * {@link com.recall.global.entity.BaseEntity}의 {@code createdAt}, {@code updatedAt}을 채우는 JPA Auditing 설정입니다.
 *
 * <p>Auditing 시각은 JVM 기본 시간대가 아니라 {@link ClockConfig}의 {@link Clock}(Asia/Seoul)으로 만듭니다.
 * 서버나 CI의 시간대 설정과 관계없이 한국 시간으로 저장되고, 테스트에서는 고정된 {@code Clock}으로 바꿀 수 있습니다.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaAuditingConfig {

    @Bean
    public DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(LocalDateTime.now(clock));
    }
}
