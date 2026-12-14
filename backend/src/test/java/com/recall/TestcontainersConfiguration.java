package com.recall;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트용 MySQL 8.4 컨테이너입니다. 로컬 Docker와 같은 버전을 씁니다.
 *
 * <p>{@code @Import(TestcontainersConfiguration.class)}를 붙인 테스트는 이 컨테이너에 접속하고,
 * 애플리케이션이 뜰 때 Flyway 마이그레이션이 실행됩니다. Docker가 실행 중이어야 합니다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    MySQLContainer mysqlContainer() {
        return new MySQLContainer(DockerImageName.parse("mysql:8.4"))
                .withEnv("TZ", "Asia/Seoul");
    }
}
