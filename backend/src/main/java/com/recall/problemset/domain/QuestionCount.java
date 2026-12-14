package com.recall.problemset.domain;

/** 문제집별 문제 수. 보관함 목록에서 문제를 모두 불러오지 않고 개수만 셉니다. */
public record QuestionCount(Long problemSetId, long count) {
}
