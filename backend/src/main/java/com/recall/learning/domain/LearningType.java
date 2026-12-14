package com.recall.learning.domain;

/** 문제 보기 응답의 {@code type}. 그 사용자가 그 문제에 답을 낸 적이 있는지(채점 전 풀이 포함)로 나뉩니다. */
public enum LearningType {
    /** 이 문제에 답을 낸 적이 없다. */
    NEW,
    /** 답을 낸 적이 있다. 채점 전인 풀이도 포함한다. */
    REVIEW
}
