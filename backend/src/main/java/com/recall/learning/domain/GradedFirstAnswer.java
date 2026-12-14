package com.recall.learning.domain;

/** 채점을 마친 첫 풀이의 답. 조회 결과로만 씁니다. {@code criterionSnapshot}은 제출 당시 저장한 O 기준입니다. */
public record GradedFirstAnswer(Long userId, String answer, Confidence confidence, GradeResult result,
                                String criterionSnapshot) {
}
