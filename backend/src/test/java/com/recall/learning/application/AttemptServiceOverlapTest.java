package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.recall.global.error.BusinessException;
import com.recall.learning.LearningIntegrationTest;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 채점과 모임 완료(공동 복습 당기기)가 겹치는 경우, 같은 사용자의 동시 제출이 여러 건인 경우를 확인합니다
 * (docs/DOMAIN_RULES.md "개인 학습", "토론과 모임 완료"). 겹침은 시각 장치로 보장합니다.
 */
class AttemptServiceOverlapTest extends LearningIntegrationTest {

    private static final long TIMEOUT_SECONDS = 40;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final LocalDate LATEST = TODAY.plusDays(1);
    private static final int SUBMIT_THREADS = 6;
    private static final int ITERATIONS = 10;

    @Autowired
    private AttemptService attemptService;
    @Autowired
    private ReviewScheduleWriter writer;
    @Autowired
    private PlatformTransactionManager txManager;

    private Long submit() {
        return attemptService.submit(fixture.userId(), fixture.questionId(),
                new SubmitAttemptRequest("답", Confidence.CONFIDENT)).attemptId();
    }

    /** 복습 상태가 이미 있고 다음 복습일이 당겨질 수 있는(TODAY+10) 상태에서 채점 전 풀이 하나를 만든다. */
    private Long prepareGradableAttemptWithPullableState() {
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of(fixture.userId()));
        Long first = submit();
        attemptService.grade(fixture.userId(), first, new GradeRequest(GradeResult.X));
        jdbcTemplate.update("UPDATE review_state SET next_review_date = ? WHERE user_id = ? AND question_id = ?",
                TODAY.plusDays(10), fixture.userId(), fixture.questionId());
        return submit();
    }

    private long version() {
        return jdbcTemplate.queryForObject("SELECT version FROM review_state WHERE user_id = ? AND question_id = ?",
                Long.class, fixture.userId(), fixture.questionId());
    }

    private LocalDate nextReviewDate() {
        return jdbcTemplate.queryForObject(
                "SELECT next_review_date FROM review_state WHERE user_id = ? AND question_id = ?", LocalDate.class,
                fixture.userId(), fixture.questionId());
    }

    private String attemptStatus(Long attemptId) {
        return jdbcTemplate.queryForObject("SELECT status FROM attempt WHERE id = ?", String.class, attemptId);
    }

    /** 당기기가 상태를 불러 고친 뒤 커밋하기 전에 채점이 먼저 끝나면, 당기기 쪽이 실패하고 다시 하면 성공한다. */
    @Test
    void gradeCommitsWhilePullForwardHoldsStaleState_pullFailsAndRetrySucceeds() throws Exception {
        Long target = prepareGradableAttemptWithPullableState();
        CountDownLatch pulled = new CountDownLatch(1);
        CountDownLatch gradeDone = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> pull = pool.submit(() -> {
                try {
                    new TransactionTemplate(txManager).executeWithoutResult(s -> {
                        writer.pullForwardReview(fixture.studyId(), fixture.questionId(), LATEST);
                        pulled.countDown(); // 불러 고친 상태(아직 커밋 전)
                        await(gradeDone);
                    });
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            });
            assertThat(pulled.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

            attemptService.grade(fixture.userId(), target, new GradeRequest(GradeResult.O)); // 채점이 먼저 커밋
            gradeDone.countDown();

            Throwable pullError = pull.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            assertThat(pullError).isInstanceOf(ObjectOptimisticLockingFailureException.class);
        } finally {
            gradeDone.countDown();
            pool.shutdownNow();
        }
        assertThat(attemptStatus(target)).isEqualTo("GRADED");
        assertThat(nextReviewDate()).isAfter(LATEST); // 당기기는 반영되지 않고 채점 결과만 남음

        // 다시 시도하면 성공
        int changed = new TransactionTemplate(txManager).execute(
                s -> writer.pullForwardReview(fixture.studyId(), fixture.questionId(), LATEST));
        assertThat(changed).isEqualTo(1);
        assertThat(nextReviewDate()).isEqualTo(LATEST);
    }

    /** 채점이 상태를 불러 고친 뒤 flush하기 전에 당기기가 먼저 커밋하면, 채점이 실패하고 다시 하면 성공한다. */
    @Test
    void pullForwardCommitsWhileGradeHoldsStaleState_gradeFailsAndRetrySucceeds() throws Exception {
        Long target = prepareGradableAttemptWithPullableState();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            clock.runOnceBeforeAuditUpdate(() -> {
                try {
                    int changed = pool.submit(() -> writer.pullForwardReview(fixture.studyId(), fixture.questionId(),
                            LATEST)).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                    assertThat(changed).isEqualTo(1);
                } catch (Exception e) {
                    throw new IllegalStateException("당기기 실행 실패", e);
                }
            });

            assertThatThrownBy(
                    () -> attemptService.grade(fixture.userId(), target, new GradeRequest(GradeResult.O)))
                    .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        } finally {
            clock.reset();
            pool.shutdownNow();
        }
        assertThat(attemptStatus(target)).isEqualTo("SUBMITTED"); // 채점 전체가 롤백
        assertThat(nextReviewDate()).isEqualTo(LATEST); // 당기기만 반영
        long versionBeforeRetry = version();

        // 다시 시도하면 성공
        attemptService.grade(fixture.userId(), target, new GradeRequest(GradeResult.O));
        assertThat(attemptStatus(target)).isEqualTo("GRADED");
        assertThat(version()).isGreaterThan(versionBeforeRetry);
    }

    /** 같은 사용자가 같은 문제를 여러 스레드에서 동시에 제출: 하나만 저장, 나머지는 모두 ATTEMPT_IN_PROGRESS. */
    @Test
    void manyConcurrentFirstSubmitsSaveOneAndAllOthersAreInProgress() throws Exception {
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < ITERATIONS; i++) {
            problems.addAll(runManySubmitsAndCheck("첫 제출 #" + i));
            jdbcTemplate.update("DELETE FROM attempt WHERE user_id = ? AND question_id = ?", fixture.userId(),
                    fixture.questionId());
        }
        assertThat(problems).as("%d회 중 문제가 난 회차", ITERATIONS).isEmpty();
    }

    @Test
    void manyConcurrentResubmitsAfterGradedSaveOneAndAllOthersAreInProgress() throws Exception {
        Long first = submit();
        attemptService.grade(fixture.userId(), first, new GradeRequest(GradeResult.X));
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < ITERATIONS; i++) {
            problems.addAll(runManySubmitsAndCheck("재제출 #" + i));
            // 이번 회차에서 만든 열린 풀이만 id로 지운다
            jdbcTemplate.update("DELETE FROM attempt WHERE user_id = ? AND question_id = ? AND id <> ?",
                    fixture.userId(), fixture.questionId(), first);
        }
        assertThat(problems).as("%d회 중 문제가 난 회차", ITERATIONS).isEmpty();
    }

    /** 한 회차를 실행하고, 기대와 다른 점을 문장으로 모아 돌려줍니다(회차를 모두 돌려 빈도를 보기 위함). */
    private List<String> runManySubmitsAndCheck(String label) throws Exception {
        List<Long> before = jdbcTemplate.queryForList(
                "SELECT id FROM attempt WHERE user_id = ? AND question_id = ?", Long.class, fixture.userId(),
                fixture.questionId());
        clock.armGate(SUBMIT_THREADS);
        ExecutorService pool = Executors.newFixedThreadPool(SUBMIT_THREADS);
        List<Throwable> errors = new ArrayList<>();
        int successes = 0;
        try {
            List<Future<Throwable>> futures = new ArrayList<>();
            for (int t = 0; t < SUBMIT_THREADS; t++) {
                Callable<Throwable> task = () -> {
                    try {
                        submit();
                        return null;
                    } catch (Throwable e) {
                        return e;
                    }
                };
                futures.add(pool.submit(task));
            }
            for (Future<Throwable> f : futures) {
                Throwable result = f.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (result == null) {
                    successes++;
                } else {
                    errors.add(result);
                }
            }
        } finally {
            pool.shutdownNow();
            clock.reset();
        }

        List<Long> after = jdbcTemplate.queryForList("SELECT id FROM attempt WHERE user_id = ? AND question_id = ?",
                Long.class, fixture.userId(), fixture.questionId());
        List<Long> created = new ArrayList<>(after);
        created.removeAll(before);
        List<String> problems = new ArrayList<>();
        if (created.size() != 1) {
            problems.add(label + " 새로 저장된 풀이 수=" + created.size());
        }
        if (successes != 1) {
            problems.add(label + " 성공 수=" + successes);
        }
        for (Throwable error : errors) {
            boolean ok = error instanceof BusinessException e
                    && e.getErrorCode().code().equals("ATTEMPT_IN_PROGRESS")
                    && e.getDetails().size() == 1
                    && created.size() == 1
                    && java.util.Objects.equals(
                            ((com.recall.learning.application.dto.AttemptInProgressDetail) e.getDetails().get(0))
                                    .attemptId(), created.get(0));
            if (!ok) {
                problems.add(label + " 예상 밖 실패: " + error.getClass().getSimpleName());
            }
        }
        return problems;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("대기 시간 초과");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
