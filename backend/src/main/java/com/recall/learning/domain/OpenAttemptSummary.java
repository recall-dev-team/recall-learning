package com.recall.learning.domain;

/** 채점하지 않은 풀이의 id와 문제. 답안 같은 TEXT 열은 읽지 않으려고 따로 둔 조회 결과입니다. */
public record OpenAttemptSummary(Long attemptId, Long questionId) {
}
