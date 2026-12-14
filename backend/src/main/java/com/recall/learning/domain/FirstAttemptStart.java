package com.recall.learning.domain;

import java.time.LocalDateTime;

/** 한 문제를 처음 풀기 시작한(첫 답안을 낸) 시각. 조회 결과로만 씁니다. */
public record FirstAttemptStart(Long questionId, LocalDateTime startedAt) {
}
