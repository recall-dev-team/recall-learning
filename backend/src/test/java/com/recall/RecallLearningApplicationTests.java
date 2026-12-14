package com.recall;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 개발 환경이 맞게 구성되었는지 확인합니다: MySQL 8.4 접속, Flyway 실행, ddl-auto=validate, Asia/Seoul Clock.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class RecallLearningApplicationTests {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @Autowired
    private Clock clock;

    @Test
    void contextLoads() {
    }

    @Test
    void connectsToMySql84() {
        String version = new JdbcTemplate(dataSource).queryForObject("SELECT VERSION()", String.class);

        assertThat(version).startsWith("8.4");
    }

    @Test
    void flywayIsConfigured() {
        assertThat(flyway.getConfiguration().getLocations())
                .extracting(location -> location.getDescriptor())
                .containsExactly("classpath:db/migration");
    }

    @Test
    void clockUsesSeoulTimeZone() {
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
    }
}
