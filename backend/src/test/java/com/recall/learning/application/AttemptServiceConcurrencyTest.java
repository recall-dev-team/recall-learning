package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.global.error.BusinessException;
import com.recall.learning.LearningIntegrationTest;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.application.dto.SubmitAttemptResponse;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.domain.ReviewStateRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/**
 * 동시 제출·동시 채점을 실제 스레드 2개와 별도 트랜잭션으로 확인합니다 (docs/DOMAIN_RULES.md "개인 학습").
 *
 * <p>겹침 보장: {@link com.recall.learning.LearningTestClock#armGate}로 두 스레드가 서비스의 읽기 확인을 끝내고
 * 쓰기로 넘어가는 지점(제출은 저장 직전 Auditing, 채점은 채점 시각을 읽는 곳)에서 서로를 기다린 뒤 함께 진행합니다.
 * 그래서 어느 쪽도 상대의 커밋을 보지 못한 채 쓰기를 시작합니다.
 */
class AttemptServiceConcurrencyTest extends LearningIntegrationTest {

    private static final long TIMEOUT_SECONDS = 40;
    private static final int GRADE_THREADS = 6;
    private static final int GRADE_ITERATIONS = 10;

    @Autowired
    private AttemptService attemptService;
    @Autowired
    private ReviewStateRepository reviewStateRepository;

    /** 한 스레드의 결과: 성공 값 또는 던진 예외. */
    private record Outcome(Object value, Throwable error) {
        boolean succeeded() {
            return error == null;
        }
    }

    @Test
    void concurrentFirstSubmitsSaveOneAndRejectOtherWithAttemptId() throws Exception {
        clock.armGate(2);

        List<Outcome> outcomes = runTwice(() -> attemptService.submit(fixture.userId(), fixture.questionId(),
                new SubmitAttemptRequest("답", Confidence.CONFIDENT)));

        Long savedId = jdbcTemplate.queryForObject("SELECT id FROM attempt WHERE user_id = ? AND question_id = ?",
                Long.class, fixture.userId(), fixture.questionId());
        assertThat(attemptCount()).isEqualTo(1);
        assertOneSucceededAndOtherInProgress(outcomes, savedId);
    }

    @Test
    void concurrentResubmitsAfterGradedFirstSaveOneAndRejectOtherWithAttemptId() throws Exception {
        SubmitAttemptResponse first = attemptService.submit(fixture.userId(), fixture.questionId(),
                new SubmitAttemptRequest("답", Confidence.CONFIDENT));
        attemptService.grade(fixture.userId(), first.attemptId(), new GradeRequest(GradeResult.X));
        clock.armGate(2);

        List<Outcome> outcomes = runTwice(() -> attemptService.submit(fixture.userId(), fixture.questionId(),
                new SubmitAttemptRequest("다시", Confidence.UNSURE)));

        Long openId = jdbcTemplate.queryForObject(
                "SELECT id FROM attempt WHERE user_id = ? AND question_id = ? AND open_flag = 1", Long.class,
                fixture.userId(), fixture.questionId());
        assertThat(attemptCount()).isEqualTo(2);
        assertOneSucceededAndOtherInProgress(outcomes, openId);
    }

    @Test
    void concurrentFirstGradesOfSameAttemptApplyOnceAndOtherIsConcurrentModification() throws Exception {
        Long attemptId = submitOne();
        clock.armGate(2);

        List<Outcome> outcomes = runTwice(
                () -> attemptService.grade(fixture.userId(), attemptId, new GradeRequest(GradeResult.O)));

        assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
        Outcome loser = outcomes.stream().filter(o -> !o.succeeded()).findFirst().orElseThrow();
        assertThat(loser.error()).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode().code()).isEqualTo("CONCURRENT_MODIFICATION"));
        assertThat(reviewStateCount()).isEqualTo(1);
        assertThat(reviewStateRepository.findByUserIdAndQuestionId(fixture.userId(), fixture.questionId())
                .orElseThrow().getStep()).isEqualTo(1);

        // 다시 시도하면 ALREADY_GRADED
        clock.reset();
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> attemptService.grade(fixture.userId(), attemptId, new GradeRequest(GradeResult.O)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode().code()).isEqualTo("ALREADY_GRADED"));
    }

    @Test
    void concurrentSameDayXRegradesWithUnchangedValuesStillLetOnlyOneSucceed() throws Exception {
        // 허점 상황: 이미 같은 날 X로 채점한 ReviewState가 있어, 또 X로 채점해도 값이 하나도 안 바뀐다
        Long first = submitOne();
        attemptService.grade(fixture.userId(), first, new GradeRequest(GradeResult.X));
        Long target = submitOne();
        long versionBefore = reviewStateRepository.findByUserIdAndQuestionId(fixture.userId(), fixture.questionId())
                .orElseThrow().getVersion();
        clock.armGate(2);

        List<Outcome> outcomes = runTwice(
                () -> attemptService.grade(fixture.userId(), target, new GradeRequest(GradeResult.X)));

        assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
        Outcome loser = outcomes.stream().filter(o -> !o.succeeded()).findFirst().orElseThrow();
        // GlobalExceptionHandler가 이 예외를 400 CONCURRENT_MODIFICATION으로 바꾼다
        assertThat(loser.error()).isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(reviewStateRepository.findByUserIdAndQuestionId(fixture.userId(), fixture.questionId())
                .orElseThrow().getVersion()).isEqualTo(versionBefore + 1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM attempt WHERE id = ?", String.class, target))
                .isEqualTo("GRADED");
    }

    /** 6스레드 동시 첫 채점을 반복합니다. 매번 하나만 성공하고 나머지는 허용된 실패여야 하며 교착 상태 오류는 불허합니다. */
    @Test
    void sixThreadsGradingSameAttemptFirstTimeLetExactlyOneSucceedRepeatedly() throws Exception {
        for (int i = 0; i < GRADE_ITERATIONS; i++) {
            jdbcTemplate.update("DELETE FROM review_state WHERE user_id = ? AND question_id = ?", fixture.userId(),
                    fixture.questionId());
            Long attemptId = submitOne();
            clock.armGate(GRADE_THREADS);

            List<Outcome> outcomes = runConcurrently(GRADE_THREADS, () -> attemptService.grade(fixture.userId(),
                    attemptId, new GradeRequest(GradeResult.O)));

            assertOneGradeSucceededOthersAllowedFailures(outcomes, "첫 채점 #" + i);
            assertThat(reviewStateCount()).isEqualTo(1);
            jdbcTemplate.update("DELETE FROM attempt WHERE id = ?", attemptId);
        }
    }

    @Test
    void sixThreadsRegradingSameAttemptWithUnchangedValuesLetExactlyOneSucceedRepeatedly() throws Exception {
        attemptService.grade(fixture.userId(), submitOne(), new GradeRequest(GradeResult.X));
        for (int i = 0; i < GRADE_ITERATIONS; i++) {
            Long attemptId = submitOne();
            clock.armGate(GRADE_THREADS);

            List<Outcome> outcomes = runConcurrently(GRADE_THREADS, () -> attemptService.grade(fixture.userId(),
                    attemptId, new GradeRequest(GradeResult.X)));

            assertOneGradeSucceededOthersAllowedFailures(outcomes, "재채점 #" + i);
        }
    }

    private void assertOneGradeSucceededOthersAllowedFailures(List<Outcome> outcomes, String label) {
        assertThat(outcomes).as(label + " 성공 수").filteredOn(Outcome::succeeded).hasSize(1);
        for (Outcome o : outcomes) {
            if (o.succeeded()) {
                continue;
            }
            boolean allowed = o.error() instanceof ObjectOptimisticLockingFailureException
                    || (o.error() instanceof BusinessException e
                    && List.of("CONCURRENT_MODIFICATION", "ALREADY_GRADED").contains(e.getErrorCode().code()));
            assertThat(allowed).as(label + " 허용되지 않은 실패: " + o.error()).isTrue();
        }
    }

    private void assertOneSucceededAndOtherInProgress(List<Outcome> outcomes, Long expectedAttemptId) {
        assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
        Outcome loser = outcomes.stream().filter(o -> !o.succeeded()).findFirst().orElseThrow();
        assertThat(loser.error()).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getErrorCode().code()).isEqualTo("ATTEMPT_IN_PROGRESS");
            assertThat(e.getDetails()).hasSize(1);
            assertThat(e.getDetails().get(0)).hasFieldOrPropertyWithValue("attemptId", expectedAttemptId);
        });
    }

    private Long submitOne() {
        return attemptService.submit(fixture.userId(), fixture.questionId(),
                new SubmitAttemptRequest("답", Confidence.CONFIDENT)).attemptId();
    }

    /** 같은 작업을 스레드 2개에서 실행하고 각 결과(성공 값 또는 예외)를 모읍니다. 시작 시점 맞추기는 Clock 게이트가 합니다. */
    private List<Outcome> runTwice(Callable<Object> task) throws Exception {
        return runConcurrently(2, task);
    }

    private List<Outcome> runConcurrently(int threads, Callable<Object> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Outcome>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    try {
                        return new Outcome(task.call(), null);
                    } catch (Throwable t) {
                        return new Outcome(null, t);
                    }
                }));
            }
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> f : futures) {
                outcomes.add(f.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
            clock.reset();
        }
    }

    private int attemptCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attempt WHERE user_id = ? AND question_id = ?",
                Integer.class, fixture.userId(), fixture.questionId());
    }

    private int reviewStateCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM review_state WHERE user_id = ? AND question_id = ?", Integer.class,
                fixture.userId(), fixture.questionId());
    }
}
