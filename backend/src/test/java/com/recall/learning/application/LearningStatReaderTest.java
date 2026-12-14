package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.recall.TestcontainersConfiguration;
import com.recall.learning.application.dto.FirstAttemptStatInfo;
import com.recall.learning.domain.Attempt;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.infrastructure.LearningTestData;
import com.recall.learning.infrastructure.LearningTestData.Fixture;
import com.recall.study.application.StudyAccessReader;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL(Testcontainers)에서 첫 풀이 집계 쿼리를 확인합니다. 테스트마다 롤백됩니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class LearningStatReaderTest {

    private static final LocalDateTime GRADED_AT = LocalDateTime.of(2026, 12, 13, 10, 0);

    @Autowired
    private LearningStatReader reader;
    @Autowired
    private AttemptRepository attemptRepository;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoBean
    private StudyAccessReader studyAccessReader;

    private Fixture fixture;
    private long q1;
    private long q2;
    private long u1;
    private long u2;
    private long u3;

    @BeforeEach
    void setUp() {
        LearningTestData data = new LearningTestData(jdbcTemplate);
        String suffix = UUID.randomUUID().toString().replace("-", "");
        fixture = data.insertFixture("stat-" + suffix, "S" + suffix.substring(0, 5).toUpperCase());
        q1 = fixture.questionId();
        q2 = data.insertExtraQuestion(fixture, 2);
        u1 = fixture.userId();
        u2 = data.insertUser("stat-2-" + suffix);
        u3 = data.insertUser("stat-3-" + suffix);
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of(u1, u2, u3));
    }

    private void solve(long userId, long questionId, Confidence confidence, GradeResult result, boolean first) {
        Attempt attempt = Attempt.submit(userId, questionId, "답", confidence, "기준", first);
        if (result != null) {
            attempt.grade(result, GRADED_AT);
        }
        attemptRepository.save(attempt);
        em.flush();
    }

    private List<FirstAttemptStatInfo> stats(Long... ids) {
        em.clear();
        return reader.firstAttemptStats(fixture.studyId(), List.of(ids));
    }

    @Test
    void statsFollowQuestionIdOrderAndIncludeZeros() {
        solve(u1, q2, Confidence.CONFIDENT, GradeResult.O, true);

        assertThat(stats(q1, q2)).containsExactly(
                new FirstAttemptStatInfo(q1, 0, 0, 0, 0),
                new FirstAttemptStatInfo(q2, 1, 1, 0, 0));
        assertThat(stats(q2, q1)).extracting(FirstAttemptStatInfo::questionId).containsExactly(q2, q1);
    }

    @Test
    void ungradedAttemptsAreExcluded() {
        solve(u1, q1, Confidence.CONFIDENT, null, true);

        assertThat(stats(q1)).containsExactly(new FirstAttemptStatInfo(q1, 0, 0, 0, 0));
    }

    @Test
    void retriesAreExcluded() {
        solve(u1, q1, Confidence.UNSURE, GradeResult.X, true);
        solve(u1, q1, Confidence.CONFIDENT, GradeResult.O, false);

        assertThat(stats(q1)).containsExactly(new FirstAttemptStatInfo(q1, 1, 0, 1, 0));
    }

    @Test
    void withdrawnMembersAreExcluded() {
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of(u1, u2));
        solve(u1, q1, Confidence.UNSURE, GradeResult.O, true);
        solve(u3, q1, Confidence.UNSURE, GradeResult.O, true);

        assertThat(stats(q1)).containsExactly(new FirstAttemptStatInfo(q1, 1, 1, 0, 0));
    }

    @Test
    void confidentWrongCountsOnlyConfidentAndWrong() {
        solve(u1, q1, Confidence.CONFIDENT, GradeResult.X, true);
        solve(u2, q1, Confidence.UNSURE, GradeResult.X, true);
        solve(u3, q1, Confidence.CONFIDENT, GradeResult.O, true);

        assertThat(stats(q1)).containsExactly(new FirstAttemptStatInfo(q1, 3, 1, 2, 1));
    }

    @Test
    void noActiveMembersGivesZeroPerQuestion() {
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of());
        solve(u1, q1, Confidence.UNSURE, GradeResult.O, true);

        assertThat(stats(q1, q2)).containsExactly(
                new FirstAttemptStatInfo(q1, 0, 0, 0, 0),
                new FirstAttemptStatInfo(q2, 0, 0, 0, 0));
    }

    @Test
    void completedCountPerActiveMemberIncludesZeros() {
        solve(u1, q1, Confidence.UNSURE, GradeResult.O, true);
        solve(u1, q2, Confidence.UNSURE, GradeResult.X, true);
        solve(u1, q2, Confidence.UNSURE, GradeResult.O, false); // 재풀이는 세지 않음
        solve(u2, q1, Confidence.UNSURE, null, true); // 채점 전은 세지 않음
        em.clear();

        assertThat(reader.completedCountByMember(fixture.studyId(), List.of(q1, q2)))
                .containsOnly(Map.entry(u1, 2), Map.entry(u2, 0), Map.entry(u3, 0));
    }

    @Test
    void completedCountExcludesWithdrawnMembers() {
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of(u1));
        solve(u1, q1, Confidence.UNSURE, GradeResult.O, true);
        solve(u2, q1, Confidence.UNSURE, GradeResult.O, true);
        em.clear();

        assertThat(reader.completedCountByMember(fixture.studyId(), List.of(q1)))
                .containsOnly(Map.entry(u1, 1));
    }

    @Test
    void completedCountWithNoQuestionsGivesZeroPerMember() {
        assertThat(reader.completedCountByMember(fixture.studyId(), List.of()))
                .containsOnly(Map.entry(u1, 0), Map.entry(u2, 0), Map.entry(u3, 0));
    }

    @Test
    void hasAnyAttemptCountsUngradedAndWithdrawn() {
        assertThat(reader.hasAnyAttempt(List.of(q1, q2))).isFalse();

        solve(u3, q2, Confidence.UNSURE, null, true); // 채점 전
        given(studyAccessReader.activeMemberIds(fixture.studyId())).willReturn(List.of(u1)); // u3는 탈퇴
        em.clear();

        assertThat(reader.hasAnyAttempt(List.of(q1))).isFalse();
        assertThat(reader.hasAnyAttempt(List.of(q1, q2))).isTrue();
    }

    @Test
    void emptyInputsReturnEmptyResults() {
        assertThat(reader.firstAttemptStats(fixture.studyId(), List.of())).isEmpty();
        assertThat(reader.hasAnyAttempt(List.of())).isFalse();
    }
}
