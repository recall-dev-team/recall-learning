package com.recall.learning.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.TestcontainersConfiguration;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.domain.ReviewState;
import com.recall.learning.domain.ReviewStateRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL(Testcontainers)에서 ReviewState 매핑, 고유 제약, 낙관적 락을 확인합니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class ReviewStateRepositoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    @Autowired
    private ReviewStateRepository reviewStateRepository;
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

    private ReviewState newState() {
        return ReviewState.firstGrade(userId, questionId, GradeResult.X, true, TODAY);
    }

    @Test
    void savesAndReloadsByUserAndQuestion() {
        reviewStateRepository.save(newState());
        em.flush();
        em.clear();

        ReviewState found = reviewStateRepository.findByUserIdAndQuestionId(userId, questionId).orElseThrow();

        assertThat(found.getStep()).isZero();
        assertThat(found.getNextReviewDate()).isEqualTo(TODAY.plusDays(1));
        assertThat(found.isLastConfidentWrong()).isTrue();
        assertThat(found.getVersion()).isZero();
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void findReturnsEmptyWhenAbsent() {
        assertThat(reviewStateRepository.findByUserIdAndQuestionId(userId, questionId)).isEmpty();
    }

    @Test
    void secondStateForSameUserAndQuestionViolatesUniqueConstraint() {
        reviewStateRepository.save(newState());

        assertThatThrownBy(() -> reviewStateRepository.save(newState()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_review_state_user_id_question_id");
    }

    @Test
    void updateIncrementsVersion() {
        Long id = reviewStateRepository.save(newState()).getId();
        em.flush();
        em.clear();

        reviewStateRepository.findByUserIdAndQuestionId(userId, questionId).orElseThrow()
                .applyGrade(GradeResult.O, false, TODAY);
        em.flush();
        em.clear();

        ReviewState found = reviewStateRepository.findByUserIdAndQuestionId(userId, questionId).orElseThrow();
        assertThat(found.getId()).isEqualTo(id);
        assertThat(found.getVersion()).isEqualTo(1L);
        assertThat(found.getStep()).isEqualTo(1);
    }

    @Test
    void savingStaleStateThrowsOptimisticLockException() {
        reviewStateRepository.save(newState());
        em.flush();
        em.clear();

        ReviewState stale = reviewStateRepository.findByUserIdAndQuestionId(userId, questionId).orElseThrow();
        em.detach(stale); // version 0 사본을 들고 있는 다른 트랜잭션 역할

        ReviewState current = reviewStateRepository.findByUserIdAndQuestionId(userId, questionId).orElseThrow();
        current.applyGrade(GradeResult.O, false, TODAY);
        em.flush(); // version 1로 올라감
        em.clear();

        stale.applyGrade(GradeResult.O, false, TODAY);

        assertThatThrownBy(() -> {
            reviewStateRepository.save(stale);
            em.flush();
        }).isInstanceOf(OptimisticLockingFailureException.class);
    }
}
