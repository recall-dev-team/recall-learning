package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.global.error.BusinessException;
import com.recall.learning.LearningIntegrationTest;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.GradeResponse;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.application.dto.SubmitAttemptResponse;
import com.recall.learning.domain.AttemptStatus;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.domain.ReviewIntervalPolicy;
import com.recall.learning.domain.ReviewState;
import com.recall.learning.domain.ReviewStateRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 제출과 채점 규칙을 실제 MySQL과 고정 Clock으로 확인합니다 (docs/API_SPEC.md "개인 학습", docs/DOMAIN_RULES.md "개인 학습"). */
class AttemptServiceTest extends LearningIntegrationTest {

    @Autowired
    private AttemptService attemptService;
    @Autowired
    private ReviewStateRepository reviewStateRepository;

    @Test
    void firstSubmitIsFirstAndStoresCriterionSnapshot() {
        SubmitAttemptResponse response = submit(Confidence.CONFIDENT);

        assertThat(response.isFirst()).isTrue();
        assertThat(response.status()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(response.modelAnswer()).isEqualTo("모범 답안");
        assertThat(response.criterion()).isEqualTo("O 기준");
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT criterion_snapshot, first_flag, open_flag, status FROM attempt WHERE id = ?",
                response.attemptId());
        assertThat(row).containsEntry("criterion_snapshot", "O 기준").containsEntry("status", "SUBMITTED");
        assertThat(((Number) row.get("first_flag")).intValue()).isEqualTo(1);
        assertThat(((Number) row.get("open_flag")).intValue()).isEqualTo(1);
    }

    @Test
    void resubmitAfterGradingIsNotFirstAndKeepsFirstFlagOnOldOne() {
        SubmitAttemptResponse first = submit(Confidence.CONFIDENT);
        grade(first.attemptId(), GradeResult.X);

        SubmitAttemptResponse second = submit(Confidence.UNSURE);

        assertThat(second.isFirst()).isFalse();
        assertThat(second.attemptId()).isNotEqualTo(first.attemptId());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attempt WHERE user_id = ? AND question_id = ? AND first_flag = 1",
                Integer.class, fixture.userId(), fixture.questionId())).isEqualTo(1);
    }

    @Test
    void submitWithUngradedAttemptThrowsInProgressWithAttemptId() {
        SubmitAttemptResponse first = submit(Confidence.CONFIDENT);

        assertThatThrownBy(() -> submit(Confidence.UNSURE))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode().code()).isEqualTo("ATTEMPT_IN_PROGRESS");
                    assertThat(e.getDetails()).hasSize(1);
                    assertThat(e.getDetails().get(0)).hasFieldOrPropertyWithValue("attemptId", first.attemptId());
                });
    }

    @Test
    void criterionChangedAfterSubmitKeepsOldSnapshotAndNewSubmitUsesNewCriterion() {
        stubQuestion("옛 기준");
        SubmitAttemptResponse old = submit(Confidence.CONFIDENT);
        stubQuestion("새 기준");
        grade(old.attemptId(), GradeResult.O); // 풀이 중 기준이 바뀌어도 채점은 제출 당시 기준으로 남는다

        SubmitAttemptResponse fresh = submit(Confidence.CONFIDENT);

        assertThat(fresh.criterion()).isEqualTo("새 기준");
        assertThat(attemptService.getAttempt(fixture.userId(), old.attemptId()).criterion()).isEqualTo("옛 기준");
        assertThat(attemptService.getAttempt(fixture.userId(), fresh.attemptId()).criterion()).isEqualTo("새 기준");
    }

    @Test
    void firstGradeOCreatesReviewStateAtStep1ThreeDaysLater() {
        SubmitAttemptResponse a = submit(Confidence.CONFIDENT);

        GradeResponse response = grade(a.attemptId(), GradeResult.O);

        assertThat(response.step()).isEqualTo(1);
        assertThat(response.nextReviewDate()).isEqualTo(LocalDate.of(2026, 12, 16));
        ReviewState state = state();
        assertThat(state.getStep()).isEqualTo(1);
        assertThat(state.getNextReviewDate()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(state.isLastConfidentWrong()).isFalse();
        assertThat(attemptService.getAttempt(fixture.userId(), a.attemptId()).result()).isEqualTo(GradeResult.O);
        assertThat(gradedAt(a.attemptId())).isEqualTo(LocalDateTime.of(2026, 12, 13, 10, 0));
    }

    @Test
    void firstGradeXCreatesReviewStateAtStep0OneDayLaterAndRecordsConfidentWrong() {
        SubmitAttemptResponse a = submit(Confidence.CONFIDENT);

        GradeResponse response = grade(a.attemptId(), GradeResult.X);

        assertThat(response.step()).isZero();
        assertThat(response.nextReviewDate()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(state().isLastConfidentWrong()).isTrue();
    }

    @Test
    void successiveOsFollowIntervalsAndXResetsStep() {
        // 1단계 3일, 2단계 7일, 3단계 14일, 그 뒤 X는 0단계 1일
        assertThat(roundTrip(GradeResult.O)).containsExactly(1, LocalDate.of(2026, 12, 16));
        assertThat(roundTrip(GradeResult.O)).containsExactly(2, LocalDate.of(2026, 12, 20));
        assertThat(roundTrip(GradeResult.O)).containsExactly(3, LocalDate.of(2026, 12, 27));
        assertThat(roundTrip(GradeResult.X)).containsExactly(0, LocalDate.of(2026, 12, 14));
        assertThat(roundTrip(GradeResult.O)).containsExactly(1, LocalDate.of(2026, 12, 16));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM review_state WHERE question_id = ?",
                Integer.class, fixture.questionId())).isEqualTo(1);
    }

    @Test
    void secondGradeIsAlreadyGradedAndScheduleStaysTheSame() {
        SubmitAttemptResponse a = submit(Confidence.CONFIDENT);
        grade(a.attemptId(), GradeResult.O);
        ReviewState before = state();

        assertThatThrownBy(() -> grade(a.attemptId(), GradeResult.X))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode().code()).isEqualTo("ALREADY_GRADED"));

        ReviewState after = state();
        assertThat(after.getStep()).isEqualTo(before.getStep());
        assertThat(after.getNextReviewDate()).isEqualTo(before.getNextReviewDate());
        assertThat(after.getVersion()).isEqualTo(before.getVersion());
        assertThat(attemptService.getAttempt(fixture.userId(), a.attemptId()).result()).isEqualTo(GradeResult.O);
    }

    @Test
    void gradeBeforeMidnightAndAfterMidnightUseSeoulDate() {
        // 2026-12-13 23:59:59 KST = 14:59:59 UTC. UTC 날짜로 계산하면 같은 날이라 틀린다.
        clock.set(Instant.parse("2026-12-13T14:59:59Z"));
        SubmitAttemptResponse a = submit(Confidence.UNSURE);
        assertThat(grade(a.attemptId(), GradeResult.X).nextReviewDate()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(gradedAt(a.attemptId())).isEqualTo(LocalDateTime.of(2026, 12, 13, 23, 59, 59));

        // 2026-12-14 00:00:00 KST
        clock.set(Instant.parse("2026-12-13T15:00:00Z"));
        SubmitAttemptResponse b = submit(Confidence.UNSURE);
        assertThat(grade(b.attemptId(), GradeResult.X).nextReviewDate()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(gradedAt(b.attemptId())).isEqualTo(LocalDateTime.of(2026, 12, 14, 0, 0, 0));
    }

    @Test
    void errorDuringFirstGradeRollsBackBothAttemptAndReviewState() {
        SubmitAttemptResponse a = submit(Confidence.CONFIDENT);
        clock.failOnAuditUpdate();

        assertThatThrownBy(() -> grade(a.attemptId(), GradeResult.O)).isNotNull();
        clock.reset();

        assertThat(attemptService.getAttempt(fixture.userId(), a.attemptId()).status())
                .isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(jdbcTemplate.queryForObject("SELECT open_flag FROM attempt WHERE id = ?", Integer.class,
                a.attemptId())).isEqualTo(1);
        assertThat(reviewStateRepository.findByUserIdAndQuestionId(fixture.userId(), fixture.questionId()))
                .isEmpty();
        // 오류 뒤에도 다시 채점할 수 있다
        assertThat(grade(a.attemptId(), GradeResult.O).step()).isEqualTo(1);
    }

    @Test
    void errorDuringRegradeRollsBackAttemptAndKeepsExistingReviewState() {
        SubmitAttemptResponse first = submit(Confidence.CONFIDENT);
        grade(first.attemptId(), GradeResult.O);
        ReviewState before = state();
        SubmitAttemptResponse second = submit(Confidence.CONFIDENT);
        clock.set(Instant.parse("2026-12-14T01:00:00Z"));
        clock.failOnAuditUpdate();

        assertThatThrownBy(() -> grade(second.attemptId(), GradeResult.X)).isNotNull();
        clock.reset();

        assertThat(attemptService.getAttempt(fixture.userId(), second.attemptId()).status())
                .isEqualTo(AttemptStatus.SUBMITTED);
        ReviewState after = state();
        assertThat(after.getStep()).isEqualTo(before.getStep());
        assertThat(after.getNextReviewDate()).isEqualTo(before.getNextReviewDate());
        assertThat(after.getVersion()).isEqualTo(before.getVersion());
    }

    @Test
    void sameDayXRegradeStillBumpsReviewStateVersion() {
        // 값이 하나도 안 바뀌는 채점(같은 날 X를 또 채점)도 version이 올라 동시 채점 충돌을 감지할 수 있어야 한다
        grade(submit(Confidence.UNSURE).attemptId(), GradeResult.X);
        ReviewState before = state();

        GradeResponse response = grade(submit(Confidence.UNSURE).attemptId(), GradeResult.X);

        ReviewState after = state();
        assertThat(response.step()).isZero();
        assertThat(after.getNextReviewDate()).isEqualTo(before.getNextReviewDate());
        assertThat(after.getVersion()).isEqualTo(before.getVersion() + 1);
    }

    @Test
    void sameDayORegradeAtMaxStepStillBumpsReviewStateVersion() {
        // 최대 단계에서 같은 날 O를 또 채점해도 단계, 복습일, 확신 오답이 모두 그대로다
        for (int i = 0; i < ReviewIntervalPolicy.MAX_STEP; i++) {
            grade(submit(Confidence.UNSURE).attemptId(), GradeResult.O);
        }
        ReviewState before = state();
        assertThat(before.getStep()).isEqualTo(ReviewIntervalPolicy.MAX_STEP);

        grade(submit(Confidence.UNSURE).attemptId(), GradeResult.O);

        ReviewState after = state();
        assertThat(after.getStep()).isEqualTo(before.getStep());
        assertThat(after.getNextReviewDate()).isEqualTo(before.getNextReviewDate());
        assertThat(after.isLastConfidentWrong()).isEqualTo(before.isLastConfidentWrong());
        assertThat(after.getVersion()).isEqualTo(before.getVersion() + 1);
    }

    private List<Object> roundTrip(GradeResult result) {
        GradeResponse response = grade(submit(Confidence.UNSURE).attemptId(), result);
        return List.of(response.step(), response.nextReviewDate());
    }

    private SubmitAttemptResponse submit(Confidence confidence) {
        return attemptService.submit(fixture.userId(), fixture.questionId(),
                new SubmitAttemptRequest("내 답", confidence));
    }

    private GradeResponse grade(Long attemptId, GradeResult result) {
        return attemptService.grade(fixture.userId(), attemptId, new GradeRequest(result));
    }

    private ReviewState state() {
        return reviewStateRepository.findByUserIdAndQuestionId(fixture.userId(), fixture.questionId()).orElseThrow();
    }

    private LocalDateTime gradedAt(Long attemptId) {
        return jdbcTemplate.queryForObject("SELECT graded_at FROM attempt WHERE id = ?", LocalDateTime.class,
                attemptId);
    }
}
