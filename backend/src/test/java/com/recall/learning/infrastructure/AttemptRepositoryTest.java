package com.recall.learning.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.TestcontainersConfiguration;
import com.recall.learning.domain.Attempt;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.AttemptStatus;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL(Testcontainers)에서 Attempt 매핑과 고유 제약을 확인합니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class AttemptRepositoryTest {

    private static final LocalDateTime GRADED_AT = LocalDateTime.of(2026, 12, 13, 10, 0);

    @Autowired
    private AttemptRepository attemptRepository;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long userId;
    private long questionId;

    @BeforeEach
    void setUp() {
        LearningTestData data = new LearningTestData(jdbcTemplate);
        userId = data.insertUser("seed-1");
        questionId = data.insertQuestion(userId, "AAAAAA");
    }

    private Attempt submit(boolean first) {
        return Attempt.submit(userId, questionId, "내 답", Confidence.CONFIDENT, "O 기준", first);
    }

    @Test
    void savesAndReloadsSubmittedAttempt() {
        Long id = attemptRepository.save(submit(true)).getId();
        em.flush();
        em.clear();

        Attempt found = attemptRepository.findById(id).orElseThrow();

        assertThat(found.getUserId()).isEqualTo(userId);
        assertThat(found.getQuestionId()).isEqualTo(questionId);
        assertThat(found.getAnswer()).isEqualTo("내 답");
        assertThat(found.getConfidence()).isEqualTo(Confidence.CONFIDENT);
        assertThat(found.getCriterionSnapshot()).isEqualTo("O 기준");
        assertThat(found.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(found.getResult()).isNull();
        assertThat(found.getFirstFlag()).isEqualTo((byte) 1);
        assertThat(found.getOpenFlag()).isEqualTo((byte) 1);
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void savesAndReloadsGradedAttempt() {
        Attempt attempt = submit(true);
        attempt.grade(GradeResult.X, GRADED_AT);
        Long id = attemptRepository.save(attempt).getId();
        em.flush();
        em.clear();

        Attempt found = attemptRepository.findById(id).orElseThrow();

        assertThat(found.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(found.getResult()).isEqualTo(GradeResult.X);
        assertThat(found.getGradedAt()).isEqualTo(GRADED_AT);
        assertThat(found.getOpenFlag()).isNull();
        assertThat(found.getFirstFlag()).isEqualTo((byte) 1);
    }

    @Test
    void gradingPersistsThroughDirtyChecking() {
        Long id = attemptRepository.save(submit(true)).getId();
        em.flush();
        em.clear();

        attemptRepository.findById(id).orElseThrow().grade(GradeResult.O, GRADED_AT);
        em.flush();
        em.clear();

        Attempt found = attemptRepository.findById(id).orElseThrow();
        assertThat(found.getResult()).isEqualTo(GradeResult.O);
        assertThat(found.getOpenFlag()).isNull();
    }

    @Test
    void secondFirstAttemptViolatesFirstFlagConstraint() {
        Attempt first = submit(true);
        first.grade(GradeResult.O, GRADED_AT); // open_flag를 비워 first_flag만 겹치게 한다
        attemptRepository.save(first);

        assertThatThrownBy(() -> attemptRepository.save(submit(true)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_attempt_user_id_question_id_first_flag");
    }

    @Test
    void secondOpenAttemptViolatesOpenFlagConstraint() {
        attemptRepository.save(submit(true));

        assertThatThrownBy(() -> attemptRepository.save(submit(false)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_attempt_user_id_question_id_open_flag");
    }

    @Test
    void canResubmitAfterGrading() {
        Attempt first = submit(true);
        first.grade(GradeResult.X, GRADED_AT);
        attemptRepository.save(first);

        Attempt second = attemptRepository.save(submit(false));
        second.grade(GradeResult.O, GRADED_AT);
        em.flush(); // 채점(open_flag 해제)이 DB에 반영된 뒤 다시 제출
        Attempt third = attemptRepository.save(submit(false));
        em.flush();

        assertThat(second.getId()).isNotNull();
        assertThat(third.getId()).isNotNull();
    }
}
