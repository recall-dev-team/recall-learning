package com.recall.meeting.application.dto;

import java.util.List;

/**
 * 범위로 고를 수 있는 문제집 하나.
 *
 * @param questionCount        문제집의 전체 문제 수
 * @param remainingQuestionIds 아직 어느 모임의 범위에도 들지 않은 문제. 문제집 안 순서
 */
public record RangeOptionResponse(Long problemSetId, String title, int questionCount,
                                  List<Long> remainingQuestionIds) {
}
