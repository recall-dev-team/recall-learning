package com.recall.problemset.domain;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 업로드한 문제집 JSON의 형식 규칙입니다 (docs/DOMAIN_RULES.md "문제집").
 *
 * <p>틀린 곳을 한 번에 고칠 수 있도록 첫 오류에서 멈추지 않고 모든 위반을 모읍니다. {@code index}는 문제의 순서(1부터)이고,
 * 문제집 전체에 대한 위반({@code title}, {@code questions})은 {@code index}가 {@code null}입니다.
 *
 * <p>문제의 세 항목은 MySQL {@code TEXT} 열에 저장되므로 UTF-8 기준 {@value #MAX_TEXT_BYTES}바이트를 넘으면 저장할 수 없습니다.
 * 요청 전체가 1MB 이하여도 한 항목이 이 한도를 넘을 수 있어 항목마다 확인합니다 (docs/ERD.md, V1 마이그레이션).
 */
public final class ProblemSetValidator {

    public static final int MAX_TITLE_LENGTH = 100;
    public static final int MIN_QUESTIONS = 1;
    public static final int MAX_QUESTIONS = 200;
    /** MySQL {@code TEXT} 열의 최대 크기(바이트). */
    public static final int MAX_TEXT_BYTES = 65_535;

    private static final String REQUIRED = "필수 항목입니다.";
    private static final String BLANK = "비어 있습니다.";

    private ProblemSetValidator() {
    }

    /** 문제 하나의 입력 값. 업로드 요청의 문제 항목이 구현합니다. */
    public interface QuestionInput {
        String question();

        String answer();

        String criterion();
    }

    /** 위반 하나. 오류 응답의 {@code details} 항목입니다. */
    public record Violation(Integer index, String field, String reason) {
    }

    public static List<Violation> validate(String title, List<? extends QuestionInput> questions) {
        List<Violation> violations = new ArrayList<>();
        checkText(violations, null, "title", title);
        if (title != null && title.length() > MAX_TITLE_LENGTH) {
            violations.add(new Violation(null, "title", MAX_TITLE_LENGTH + "자 이하여야 합니다."));
        }

        if (questions == null) {
            violations.add(new Violation(null, "questions", REQUIRED));
            return violations;
        }
        if (questions.size() < MIN_QUESTIONS || questions.size() > MAX_QUESTIONS) {
            violations.add(new Violation(null, "questions",
                    "문제는 " + MIN_QUESTIONS + "~" + MAX_QUESTIONS + "개여야 합니다."));
            if (questions.size() > MAX_QUESTIONS) {
                return violations;
            }
        }
        for (int i = 0; i < questions.size(); i++) {
            int index = i + 1;
            QuestionInput q = questions.get(i);
            checkQuestionText(violations, index, "question", q == null ? null : q.question());
            checkQuestionText(violations, index, "answer", q == null ? null : q.answer());
            checkQuestionText(violations, index, "criterion", q == null ? null : q.criterion());
        }
        return violations;
    }

    private static void checkQuestionText(List<Violation> violations, int index, String field, String value) {
        checkText(violations, index, field, value);
        if (value != null && value.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
            violations.add(new Violation(index, field, "너무 깁니다. UTF-8 기준 " + MAX_TEXT_BYTES + "바이트 이하여야 합니다."));
        }
    }

    private static void checkText(List<Violation> violations, Integer index, String field, String value) {
        if (value == null) {
            violations.add(new Violation(index, field, REQUIRED));
        } else if (value.isBlank()) {
            violations.add(new Violation(index, field, BLANK));
        }
    }
}
