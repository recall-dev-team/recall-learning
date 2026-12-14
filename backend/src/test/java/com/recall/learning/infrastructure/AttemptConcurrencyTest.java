package com.recall.learning.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.TestcontainersConfiguration;
import com.recall.learning.domain.Attempt;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.infrastructure.LearningTestData.Fixture;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 실제 MySQL(Testcontainers)에서 동시 제출의 둘째가 고유 제약으로 막히는지 확인합니다.
 * 여러 커넥션이 필요해 클래스 수준 트랜잭션 없이 커밋하고, 테스트가 만든 행만 id로 지웁니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class AttemptConcurrencyTest {

    private static final int THREADS = 2;
    private static final long TIMEOUT_SECONDS = 30;
    private static final String FIRST_FLAG_CONSTRAINT = "uk_attempt_user_id_question_id_first_flag";
    private static final String OPEN_FLAG_CONSTRAINT = "uk_attempt_user_id_question_id_open_flag";

    @Autowired
    private AttemptRepository attemptRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PlatformTransactionManager txManager;

    private LearningTestData data;
    private Fixture fixture;

    @BeforeEach
    void setUp() {
        data = new LearningTestData(jdbcTemplate);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        // 고정 시드('seed-1', 'AAAAAA')와 겹치지 않도록 매번 다른 값을 쓴다. invite_code는 6자.
        fixture = data.insertFixture("conc-" + suffix, "Z" + suffix.substring(0, 5).toUpperCase());
    }

    @AfterEach
    void tearDown() {
        if (fixture != null) {
            data.delete(fixture);
        }
    }

    @Test
    void concurrentFirstSubmitsLetOnlyOneSucceed() throws Exception {
        List<Throwable> failures = submitConcurrently(true);

        assertThat(failures).hasSize(THREADS - 1);
        assertThat(failures.get(0)).isInstanceOf(DataIntegrityViolationException.class);
        // 첫 풀이 둘은 first_flag와 open_flag가 모두 겹치므로 어느 쪽이 먼저 걸려도 고유 제약 위반이어야 한다.
        assertThat(failures.get(0).getMessage())
                .satisfiesAnyOf(
                        m -> assertThat(m).contains(FIRST_FLAG_CONSTRAINT),
                        m -> assertThat(m).contains(OPEN_FLAG_CONSTRAINT));
        assertThat(attemptCount()).isEqualTo(1);
    }

    @Test
    void concurrentResubmitsAfterGradedFirstLetOnlyOneSucceed() throws Exception {
        // 이미 채점된 첫 풀이: first_flag는 남고 open_flag는 비어 있다.
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            Attempt first = newAttempt(true);
            first.grade(GradeResult.X, LocalDateTime.of(2026, 12, 13, 10, 0));
            attemptRepository.save(first);
        });

        List<Throwable> failures = submitConcurrently(false);

        assertThat(failures).hasSize(THREADS - 1);
        assertThat(failures.get(0)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(failures.get(0).getMessage()).contains(OPEN_FLAG_CONSTRAINT);
        // 채점된 첫 풀이 1건 + 재풀이 성공 1건
        assertThat(attemptCount()).isEqualTo(2);
    }

    private Attempt newAttempt(boolean first) {
        return Attempt.submit(fixture.userId(), fixture.questionId(), "답", Confidence.UNSURE, "기준", first);
    }

    private int attemptCount() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attempt WHERE user_id = ? AND question_id = ?", Integer.class,
                fixture.userId(), fixture.questionId());
        return count;
    }

    /**
     * 같은 사용자·문제로 동시에 제출하고, 실패한 시도의 예외를 돌려줍니다.
     * 고유 제약 위반이 아닌 예외는 삼키지 않고 테스트를 실패시킵니다(Future.get이 던짐).
     */
    private List<Throwable> submitConcurrently(boolean first) throws Exception {
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            List<Future<Throwable>> futures = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!go.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("시작 신호 대기 시간 초과");
                    }
                    try {
                        new TransactionTemplate(txManager).executeWithoutResult(
                                status -> attemptRepository.save(newAttempt(first)));
                        return null;
                    } catch (DataIntegrityViolationException e) {
                        return e; // 기대하는 실패만 결과로 돌려주고, 그 밖의 예외는 그대로 전파한다
                    }
                }));
            }
            assertThat(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).as("스레드 준비").isTrue();
            go.countDown();

            List<Throwable> failures = new ArrayList<>();
            for (Future<Throwable> future : futures) {
                Throwable result = future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (result != null) {
                    failures.add(result);
                }
            }
            return failures;
        } finally {
            pool.shutdownNow();
        }
    }
}
