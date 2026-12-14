package com.recall.learning;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import com.recall.TestcontainersConfiguration;
import com.recall.learning.infrastructure.LearningTestData;
import com.recall.learning.infrastructure.LearningTestData.Fixture;
import com.recall.meeting.application.OpenRangeReader;
import com.recall.problemset.application.QuestionReader;
import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.study.application.StudyAccessReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * learning 풀이 API 통합 테스트의 공통 기반입니다. 실제 MySQL(Testcontainers), 고정 {@link LearningTestClock},
 * 아직 껍데기인 다른 도메인 계약({@code @MockitoBean})을 한 설정으로 모아 Spring 컨텍스트를 같이 씁니다.
 *
 * <p>테스트는 커밋하므로(동시성 확인에 별도 트랜잭션이 필요) 만든 행만 id로 정리합니다.
 */
@Import({TestcontainersConfiguration.class, LearningIntegrationTest.TestClockConfig.class})
@SpringBootTest
@AutoConfigureMockMvc
public abstract class LearningIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        @Primary
        LearningTestClock learningTestClock() {
            return new LearningTestClock();
        }
    }

    @MockitoBean
    protected QuestionReader questionReader;
    @MockitoBean
    protected StudyAccessReader studyAccessReader;
    @MockitoBean
    protected OpenRangeReader openRangeReader;

    @Autowired
    protected LearningTestClock clock;
    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected LearningTestData data;
    protected Fixture fixture;
    private final List<Long> extraUserIds = new ArrayList<>();

    @BeforeEach
    void setUpLearningFixture() {
        clock.reset();
        data = new LearningTestData(jdbcTemplate);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        fixture = data.insertFixture("lrn-" + suffix, "L" + suffix.substring(0, 5).toUpperCase());
        stubQuestion("O 기준");
        when(openRangeReader.isOpen(anyLong(), anyLong())).thenReturn(true);
    }

    @AfterEach
    void tearDownLearningFixture() {
        if (fixture != null) {
            data.deleteLearningRows(List.of(fixture.questionId()));
            extraUserIds.forEach(data::deleteUser);
            data.delete(fixture);
        }
        clock.reset();
    }

    /** 이 테스트의 문제를 주어진 O 기준으로 돌려주게 합니다. 다시 부르면 기준이 바뀐 것처럼 동작합니다. */
    protected QuestionInfo stubQuestion(String criterion) {
        QuestionInfo info = new QuestionInfo(fixture.questionId(), fixture.studyId(), fixture.problemSetId(),
                "테스트 문제집", 1, "문제", "모범 답안", criterion);
        when(questionReader.getQuestion(fixture.questionId())).thenReturn(Optional.of(info));
        return info;
    }

    /** 같은 스터디의 다른 사용자를 만듭니다. 테스트가 끝나면 정리됩니다. */
    protected long newOtherUser() {
        long id = data.insertUser("lrn-other-" + UUID.randomUUID().toString().replace("-", ""));
        extraUserIds.add(id);
        return id;
    }

}
