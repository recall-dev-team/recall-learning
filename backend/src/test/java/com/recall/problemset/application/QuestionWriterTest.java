package com.recall.problemset.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.TestcontainersConfiguration;
import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.problemset.domain.ProblemSet;
import com.recall.problemset.domain.ProblemSetRepository;
import com.recall.problemset.domain.QuestionRepository;
import com.recall.problemset.infrastructure.ProblemSetTestData;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 실제 MySQL에서 O 기준 변경 계약을 확인합니다 (docs/ARCHITECTURE.md §6).
 *
 * <p>부르는 쪽 트랜잭션이 없어도 변경이 저장되는지 보려고 테스트 트랜잭션을 쓰지 않고, DB를 직접 읽어 확인합니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class QuestionWriterTest {

    @Autowired
    private QuestionWriter writer;
    @Autowired
    private ProblemSetRepository problemSetRepository;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ProblemSetTestData data;
    private List<Long> questionIds;

    @BeforeEach
    void setUp() {
        data = new ProblemSetTestData(jdbcTemplate, problemSetRepository, questionRepository);
        ProblemSet problemSet = data.saveProblemSet(data.insertStudy(), data.insertUser(), "자료구조", 2);
        questionIds = data.questionIdsOf(problemSet);
    }

    @AfterEach
    void tearDown() {
        data.cleanUp();
    }

    @Test
    void changeCriterionChangesOnlyThatQuestion() {
        writer.changeCriterion(questionIds.get(0), "새 기준");

        assertThat(criterionOf(questionIds.get(0))).isEqualTo("새 기준");
        assertThat(criterionOf(questionIds.get(1))).isEqualTo("기준2");
    }

    @Test
    void changeCriterionOfUnknownQuestionIsNotFound() {
        assertThatThrownBy(() -> writer.changeCriterion(Long.MAX_VALUE, "새 기준"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GlobalErrorCode.NOT_FOUND));
    }

    private String criterionOf(Long questionId) {
        return jdbcTemplate.queryForObject("SELECT criterion FROM question WHERE id = ?", String.class, questionId);
    }
}
