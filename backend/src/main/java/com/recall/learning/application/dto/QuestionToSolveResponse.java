package com.recall.learning.application.dto;

import com.recall.learning.domain.LearningType;

/**
 * 문제 보기 응답입니다. 정답과 O 기준은 없습니다(제출 응답에서 처음 내려줍니다).
 *
 * @param unfinishedAttemptId 채점 전인 내 풀이의 id. 없으면 null이며 필드는 항상 있습니다
 */
public record QuestionToSolveResponse(Long questionId, String question, LearningType type,
                                      Long unfinishedAttemptId) {
}
