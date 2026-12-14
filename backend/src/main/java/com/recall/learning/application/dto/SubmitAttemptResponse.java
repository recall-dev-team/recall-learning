package com.recall.learning.application.dto;

import com.recall.learning.domain.AttemptStatus;

/** 풀이 제출 응답입니다. 이 응답에서 처음으로 정답과 O 기준을 내려줍니다. */
public record SubmitAttemptResponse(Long attemptId, AttemptStatus status, boolean isFirst, String modelAnswer,
                                    String criterion) {
}
