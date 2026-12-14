package com.recall.problemset.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.problemset.domain.ProblemSetValidator.QuestionInput;
import com.recall.problemset.domain.ProblemSetValidator.Violation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProblemSetValidatorTest {

    record Q(String question, String answer, String criterion) implements QuestionInput {
    }

    private static final Q VALID = new Q("질문", "정답", "기준");

    @Test
    void validProblemSetHasNoViolation() {
        assertThat(ProblemSetValidator.validate("운영체제 3장", List.of(VALID, VALID))).isEmpty();
    }

    @Test
    void collectsEveryViolationWithOneBasedIndex() {
        List<Violation> violations = ProblemSetValidator.validate("제목",
                List.of(VALID, VALID, new Q("질문", "정답", "  "), new Q("질문", null, "기준")));

        assertThat(violations).containsExactly(
                new Violation(3, "criterion", "비어 있습니다."),
                new Violation(4, "answer", "필수 항목입니다."));
    }

    @Test
    void nullQuestionItemMissesAllFields() {
        List<Violation> violations = ProblemSetValidator.validate("제목", Arrays.asList(VALID, null));

        assertThat(violations).extracting(Violation::index, Violation::field)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(2, "question"),
                        org.assertj.core.groups.Tuple.tuple(2, "answer"),
                        org.assertj.core.groups.Tuple.tuple(2, "criterion"));
    }

    @Test
    void titleIsRequiredNotBlankAndAtMost100() {
        assertThat(ProblemSetValidator.validate(null, List.of(VALID)))
                .containsExactly(new Violation(null, "title", "필수 항목입니다."));
        assertThat(ProblemSetValidator.validate(" ", List.of(VALID)))
                .containsExactly(new Violation(null, "title", "비어 있습니다."));
        assertThat(ProblemSetValidator.validate("가".repeat(100), List.of(VALID))).isEmpty();
        assertThat(ProblemSetValidator.validate("가".repeat(101), List.of(VALID)))
                .containsExactly(new Violation(null, "title", "100자 이하여야 합니다."));
    }

    @Test
    void questionTextMustFitInMysqlText() {
        String maxAscii = "a".repeat(ProblemSetValidator.MAX_TEXT_BYTES);
        assertThat(ProblemSetValidator.validate("제목", List.of(new Q(maxAscii, maxAscii, maxAscii)))).isEmpty();

        // 한글은 UTF-8로 3바이트라 21,846자면 65,538바이트 (글자 수가 아니라 바이트로 센다)
        String overKorean = "가".repeat(21_846);
        assertThat(ProblemSetValidator.validate("제목", List.of(VALID, new Q("질문", overKorean, "기준"))))
                .containsExactly(new Violation(2, "answer", "너무 깁니다. UTF-8 기준 65535바이트 이하여야 합니다."));
    }

    @Test
    void questionCountMustBeBetween1And200() {
        assertThat(ProblemSetValidator.validate("제목", null))
                .containsExactly(new Violation(null, "questions", "필수 항목입니다."));
        assertThat(ProblemSetValidator.validate("제목", List.of()))
                .containsExactly(new Violation(null, "questions", "문제는 1~200개여야 합니다."));
        assertThat(ProblemSetValidator.validate("제목", Collections.nCopies(200, VALID))).isEmpty();

        List<Q> tooMany = new ArrayList<>(Collections.nCopies(201, VALID));
        tooMany.set(0, new Q(null, null, null));
        // 개수가 넘으면 각 문제는 보지 않는다 (같은 오류가 수백 개 나오지 않게)
        assertThat(ProblemSetValidator.validate("제목", tooMany))
                .containsExactly(new Violation(null, "questions", "문제는 1~200개여야 합니다."));
    }
}
