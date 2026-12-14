package com.recall.learning.domain;

/** 문제 하나의 첫 풀이(채점 완료) 집계 쿼리 결과. 정답률 같은 파생 값은 담지 않습니다. */
public record FirstAttemptCount(Long questionId, long total, long oCount, long xCount, long confidentWrong) {
}
