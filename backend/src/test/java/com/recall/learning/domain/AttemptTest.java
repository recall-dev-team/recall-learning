package com.recall.learning.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class AttemptTest {

    private static final LocalDateTime GRADED_AT = LocalDateTime.of(2026, 12, 13, 10, 0);

    private Attempt submit(Confidence confidence, boolean first) {
        return Attempt.submit(1L, 2L, "내 답", confidence, "O 기준", first);
    }

    @Test
    void firstSubmitSetsBothFlags() {
        Attempt attempt = submit(Confidence.UNSURE, true);

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getFirstFlag()).isEqualTo((byte) 1);
        assertThat(attempt.getOpenFlag()).isEqualTo((byte) 1);
        assertThat(attempt.getResult()).isNull();
        assertThat(attempt.getGradedAt()).isNull();
    }

    @Test
    void laterSubmitHasOnlyOpenFlag() {
        Attempt attempt = submit(Confidence.UNSURE, false);

        assertThat(attempt.getFirstFlag()).isNull();
        assertThat(attempt.getOpenFlag()).isEqualTo((byte) 1);
    }

    @Test
    void gradeClearsOpenFlagAndKeepsFirstFlag() {
        Attempt attempt = submit(Confidence.CONFIDENT, true);

        attempt.grade(GradeResult.O, GRADED_AT);

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getResult()).isEqualTo(GradeResult.O);
        assertThat(attempt.getGradedAt()).isEqualTo(GRADED_AT);
        assertThat(attempt.getOpenFlag()).isNull();
        assertThat(attempt.getFirstFlag()).isEqualTo((byte) 1);
    }

    @Test
    void gradeKeepsAnswerConfidenceAndCriterion() {
        Attempt attempt = submit(Confidence.CONFIDENT, false);

        attempt.grade(GradeResult.X, GRADED_AT);

        assertThat(attempt.getAnswer()).isEqualTo("내 답");
        assertThat(attempt.getConfidence()).isEqualTo(Confidence.CONFIDENT);
        assertThat(attempt.getCriterionSnapshot()).isEqualTo("O 기준");
    }

    @Test
    void gradingTwiceThrows() {
        Attempt attempt = submit(Confidence.UNSURE, true);
        attempt.grade(GradeResult.O, GRADED_AT);

        assertThatThrownBy(() -> attempt.grade(GradeResult.X, GRADED_AT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(attempt.getResult()).isEqualTo(GradeResult.O);
    }

    @Test
    void confidentWrongOnlyWhenConfidentAndX() {
        Attempt confidentWrong = submit(Confidence.CONFIDENT, true);
        confidentWrong.grade(GradeResult.X, GRADED_AT);
        Attempt confidentRight = submit(Confidence.CONFIDENT, true);
        confidentRight.grade(GradeResult.O, GRADED_AT);
        Attempt unsureWrong = submit(Confidence.UNSURE, true);
        unsureWrong.grade(GradeResult.X, GRADED_AT);

        assertThat(confidentWrong.isConfidentWrong()).isTrue();
        assertThat(confidentRight.isConfidentWrong()).isFalse();
        assertThat(unsureWrong.isConfidentWrong()).isFalse();
        assertThat(submit(Confidence.CONFIDENT, true).isConfidentWrong()).isFalse();
    }
}
