package com.recall.problemset.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.TestcontainersConfiguration;
import com.recall.problemset.domain.ProblemSet;
import com.recall.problemset.domain.ProblemSetRepository;
import com.recall.problemset.domain.QuestionRepository;
import com.recall.problemset.infrastructure.ProblemSetTestData;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 실제 MySQL에서 문제집 사용 표시 계약을 확인합니다 (docs/CONVENTIONS.md "도메인 간 계약").
 *
 * <p>부르는 쪽 트랜잭션이 없어도 변경이 저장되는지 보려고 테스트 트랜잭션을 쓰지 않고, DB를 직접 읽어 확인합니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ProblemSetWriterTest {

    @Autowired
    private ProblemSetWriter writer;
    @Autowired
    private ProblemSetRepository problemSetRepository;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ProblemSetTestData data;
    private ProblemSet first;
    private ProblemSet second;
    private ProblemSet untouched;

    @BeforeEach
    void setUp() {
        data = new ProblemSetTestData(jdbcTemplate, problemSetRepository, questionRepository);
        long studyId = data.insertStudy();
        long uploaderId = data.insertUser();
        first = data.saveProblemSet(studyId, uploaderId, "첫째", 1);
        second = data.saveProblemSet(studyId, uploaderId, "둘째", 1);
        untouched = data.saveProblemSet(studyId, uploaderId, "그대로", 1);
    }

    @AfterEach
    void tearDown() {
        data.cleanUp();
    }

    @Test
    void markInUseTurnsOnOnlyGivenProblemSetsAndSkipsUnknownIds() {
        writer.markInUse(Arrays.asList(first.getId(), second.getId(), Long.MAX_VALUE, null));

        assertThat(inUse(first)).isTrue();
        assertThat(inUse(second)).isTrue();
        assertThat(inUse(untouched)).isFalse();
    }

    @Test
    void unmarkInUseTurnsOffGivenProblemSets() {
        writer.markInUse(List.of(first.getId(), second.getId()));

        writer.unmarkInUse(List.of(first.getId()));

        assertThat(inUse(first)).isFalse();
        assertThat(inUse(second)).isTrue();
    }

    @Test
    void markingTwiceAndEmptyInputAreHarmless() {
        writer.markInUse(List.of(first.getId(), first.getId()));
        writer.markInUse(List.of(first.getId()));
        writer.unmarkInUse(List.of());

        assertThat(inUse(first)).isTrue();
    }

    private boolean inUse(ProblemSet problemSet) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT in_use FROM problem_set WHERE id = ?",
                Boolean.class, problemSet.getId()));
    }
}
