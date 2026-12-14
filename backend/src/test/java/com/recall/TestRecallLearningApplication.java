package com.recall;

import org.springframework.boot.SpringApplication;

/**
 * 로컬 MySQL 없이 Testcontainers MySQL로 애플리케이션을 띄웁니다: {@code ./gradlew bootTestRun}.
 * 데이터는 실행이 끝나면 사라집니다. 평소 개발에는 compose.yaml의 MySQL을 씁니다.
 */
public class TestRecallLearningApplication {

    public static void main(String[] args) {
        SpringApplication.from(RecallLearningApplication::main)
                .with(TestcontainersConfiguration.class)
                .run(args);
    }
}
