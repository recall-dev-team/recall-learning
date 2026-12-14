package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.recall.TestcontainersConfiguration;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.domain.ReviewState;
import com.recall.learning.domain.ReviewStateRepository;
import com.recall.learning.infrastructure.LearningTestData;
import com.recall.learning.infrastructure.LearningTestData.Fixture;
import com.recall.study.application.StudyAccessReader;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 실제 MySQL(Testcontainers)에서 공동 복습 당기기를 확인합니다. 롤백·낙관적 락 시나리오는 실제 커밋이 필요해
 * 클래스 수준 트랜잭션 없이 커밋하고, 테스트가 만든 행만 id로 지웁니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ReviewScheduleWriterTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final LocalDate LATEST = TODAY.plusDays(3);

    @Autowired
    private ReviewScheduleWriter writer;
    @Autowired
    private ReviewStateRepository reviewStateRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PlatformTransactionManager txManager;
    @Autowired
    private EntityManager em;
    @MockitoBean
    private StudyAccessReader studyAccessReader;

    private LearningTestData data;
    private Fixture fixture;
    private long q1;
    private long q2;
    private long u1;
    private long u2;
    private long u3;
    private long outsider;

    @BeforeEach
    void setUp() {
        data = new LearningTestData(jdbcTemplate);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        fixture = data.insertFixture("rsw-" + suffix, "R" + suffix.substring(0, 5).toUpperCase());
        q1 = fixture.questionId();
        q2 = data.insertExtraQuestion(fixture, 2);
        u1 = fixture.userId();
        u2 = data.insertUser("rsw-2-" + suffix);
        u3 = data.insertUser("rsw-3-" + suffix);
        outsider = data.insertUser("rsw-out-" + suffix);
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of(u1, u2, u3));
    }

    @AfterEach
    void tearDown() {
        if (fixture == null) {
            return;
        }
        data.deleteLearningRows(List.of(q1, q2));
        data.deleteQuestion(q2);
        data.delete(fixture);
        data.deleteUser(u2);
        data.deleteUser(u3);
        data.deleteUser(outsider);
    }

    /** 오답 첫 채점 상태(단계 0)를 만들고 다음 복습일을 지정한 날짜로 맞춥니다. */
    private void state(long userId, long questionId, LocalDate nextReviewDate) {
        new TransactionTemplate(txManager).executeWithoutResult(s -> {
            ReviewState rs = ReviewState.firstGrade(userId, questionId, GradeResult.X, false, TODAY);
            reviewStateRepository.save(rs);
            em.flush();
            jdbcTemplate.update("UPDATE review_state SET next_review_date = ? WHERE id = ?", nextReviewDate,
                    rs.getId());
        });
    }

    private LocalDate nextDate(long userId, long questionId) {
        return jdbcTemplate.queryForObject(
                "SELECT next_review_date FROM review_state WHERE user_id = ? AND question_id = ?", LocalDate.class,
                userId, questionId);
    }

    private long version(long userId, long questionId) {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM review_state WHERE user_id = ? AND question_id = ?", Long.class, userId,
                questionId);
    }

    private int step(long userId, long questionId) {
        return jdbcTemplate.queryForObject(
                "SELECT step FROM review_state WHERE user_id = ? AND question_id = ?", Integer.class, userId,
                questionId);
    }

    @Test
    void pullsLaterDatesForwardAndKeepsEarlierOrEqual() {
        state(u1, q1, TODAY.plusDays(10)); // 당겨짐
        state(u2, q1, TODAY.plusDays(1)); // 이미 빠름
        state(u3, q1, LATEST); // 같은 날짜

        int changed = writer.pullForwardReview(fixture.studyId(), q1, LATEST);

        assertThat(changed).isEqualTo(1);
        assertThat(nextDate(u1, q1)).isEqualTo(LATEST);
        assertThat(nextDate(u2, q1)).isEqualTo(TODAY.plusDays(1));
        assertThat(nextDate(u3, q1)).isEqualTo(LATEST);
    }

    @Test
    void keepsStepAndIncrementsVersionOnlyForChanged() {
        state(u1, q1, TODAY.plusDays(10));
        state(u2, q1, TODAY.plusDays(1));
        int stepBefore = step(u1, q1);

        writer.pullForwardReview(fixture.studyId(), q1, LATEST);

        assertThat(step(u1, q1)).isEqualTo(stepBefore);
        assertThat(version(u1, q1)).isEqualTo(1L);
        assertThat(version(u2, q1)).isZero();
    }

    @Test
    void skipsWithdrawnMembersMissingStatesAndOtherQuestions() {
        state(u1, q1, TODAY.plusDays(10));
        state(outsider, q1, TODAY.plusDays(10)); // 구성원 아님(탈퇴)
        state(u2, q2, TODAY.plusDays(10)); // 다른 문제
        // u3는 q1 상태 없음

        int changed = writer.pullForwardReview(fixture.studyId(), q1, LATEST);

        assertThat(changed).isEqualTo(1);
        assertThat(nextDate(u1, q1)).isEqualTo(LATEST);
        assertThat(nextDate(outsider, q1)).isEqualTo(TODAY.plusDays(10));
        assertThat(nextDate(u2, q2)).isEqualTo(TODAY.plusDays(10));
    }

    @Test
    void noActiveMembersReturnsZero() {
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of());
        state(u1, q1, TODAY.plusDays(10));

        assertThat(writer.pullForwardReview(fixture.studyId(), q1, LATEST)).isZero();
        assertThat(nextDate(u1, q1)).isEqualTo(TODAY.plusDays(10));
    }

    @Test
    void rollsBackTogetherWithCallersTransaction() {
        state(u1, q1, TODAY.plusDays(10));
        state(u2, q1, TODAY.plusDays(10));

        new TransactionTemplate(txManager).executeWithoutResult(s -> {
            assertThat(writer.pullForwardReview(fixture.studyId(), q1, LATEST)).isEqualTo(2);
            s.setRollbackOnly();
        });

        assertThat(nextDate(u1, q1)).isEqualTo(TODAY.plusDays(10));
        assertThat(nextDate(u2, q1)).isEqualTo(TODAY.plusDays(10));
        assertThat(version(u1, q1)).isZero();
    }

    @Test
    void concurrentGradeCausesOptimisticLockExceptionAndNothingIsApplied() {
        state(u1, q1, TODAY.plusDays(10));
        state(u2, q1, TODAY.plusDays(10));

        TransactionTemplate caller = new TransactionTemplate(txManager);
        TransactionTemplate otherTx = new TransactionTemplate(txManager);
        otherTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> caller.executeWithoutResult(s -> {
            writer.pullForwardReview(fixture.studyId(), q1, LATEST); // 상태를 불러 메모리에서 고침(아직 flush 전)
            // 같은 시점의 채점: 다른 트랜잭션이 u2의 상태를 먼저 갱신하고 커밋해 version이 올라감
            otherTx.executeWithoutResult(t -> {
                ReviewState other = reviewStateRepository.findByUserIdAndQuestionId(u2, q1).orElseThrow();
                other.applyGrade(GradeResult.O, false, TODAY);
            });
            // 커밋 시점 flush에서 version이 어긋나 예외가 납니다(스프링이 변환).
        })).isInstanceOf(OptimisticLockingFailureException.class);

        // 채점 쪽만 반영되고, 당기기는 u1에게도 반영되지 않음
        assertThat(nextDate(u1, q1)).isEqualTo(TODAY.plusDays(10));
        assertThat(version(u1, q1)).isZero();
        assertThat(version(u2, q1)).isEqualTo(1L);
        assertThat(step(u2, q1)).isEqualTo(1); // 채점 결과(단계 상승)가 그대로 남음
    }
}
