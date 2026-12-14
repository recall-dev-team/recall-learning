package com.recall.learning.domain;

/** 구성원 한 명의 첫 풀이 채점 완료 수 집계 쿼리 결과. */
public record MemberCompletedCount(Long userId, long completed) {
}
