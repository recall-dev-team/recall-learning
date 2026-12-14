package com.recall.learning.application.dto;

import com.recall.learning.domain.AttemptStatus;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;

/**
 * 풀이 하나의 조회 응답입니다. {@code criterion}은 제출 당시 저장한 O 기준이고, {@code result}는 채점 전에는 null입니다.
 */
public record AttemptResponse(Long attemptId, Long questionId, String answer, Confidence confidence,
                              String modelAnswer, String criterion, AttemptStatus status, GradeResult result) {
}
