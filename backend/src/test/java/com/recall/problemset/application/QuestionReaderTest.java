package com.recall.problemset.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.TestcontainersConfiguration;
import com.recall.problemset.application.dto.QuestionInfo;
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
 * 실제 MySQL에서 문제 읽기 계약을 확인합니다 (docs/CONVENTIONS.md "도메인 간 계약").
 *
 * <p>부르는 쪽 트랜잭션이 없어도 문제집 정보를 읽을 수 있는지(지연 로딩 오류가 없는지) 보려고 테스트 트랜잭션을 쓰지 않습니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class QuestionReaderTest {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;

    @Autowired
    private QuestionReader reader;
    @Autowired
    private ProblemSetRepository problemSetRepository;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ProblemSetTestData data;
    private long studyId;
    private ProblemSet problemSet;
    private List<Long> questionIds;

    @BeforeEach
    void setUp() {
        data = new ProblemSetTestData(jdbcTemplate, problemSetRepository, questionRepository);
        studyId = data.insertStudy();
        problemSet = data.saveProblemSet(studyId, data.insertUser(), "운영체제 3장", 3);
        questionIds = data.questionIdsOf(problemSet);
    }

    @AfterEach
    void tearDown() {
        data.cleanUp();
    }

    @Test
    void getQuestionFillsProblemSetInfo() {
        QuestionInfo info = reader.getQuestion(questionIds.get(0)).orElseThrow();

        assertThat(info).isEqualTo(new QuestionInfo(questionIds.get(0), studyId, problemSet.getId(), "운영체제 3장",
                1, "질문1", "정답1", "기준1"));
    }

    @Test
    void getQuestionOfUnknownIdIsEmpty() {
        assertThat(reader.getQuestion(UNKNOWN_ID)).isEmpty();
        assertThat(reader.getQuestion(null)).isEmpty();
    }

    @Test
    void getQuestionsKeepsRequestOrderAndSkipsUnknownIds() {
        List<Long> request = Arrays.asList(questionIds.get(2), UNKNOWN_ID, questionIds.get(0), null);

        List<QuestionInfo> result = reader.getQuestions(request);

        assertThat(result).extracting(QuestionInfo::questionId).containsExactly(questionIds.get(2), questionIds.get(0));
        assertThat(result).extracting(QuestionInfo::studyId).containsOnly(studyId);
    }

    @Test
    void getQuestionsOfEmptyRequestIsEmpty() {
        assertThat(reader.getQuestions(List.of())).isEmpty();
    }

    @Test
    void questionsOfReturnsQuestionsInOrderNo() {
        // 문제는 역순으로 저장했으므로 저장 순서가 아니라 order_no 순서여야 한다
        List<QuestionInfo> result = reader.questionsOf(problemSet.getId());

        assertThat(result).extracting(QuestionInfo::orderNo).containsExactly(1, 2, 3);
        assertThat(result).extracting(QuestionInfo::problemSetTitle).containsOnly("운영체제 3장");
    }

    @Test
    void questionsOfUnknownProblemSetIsEmpty() {
        assertThat(reader.questionsOf(UNKNOWN_ID)).isEmpty();
        assertThat(reader.questionsOf(null)).isEmpty();
    }
}
