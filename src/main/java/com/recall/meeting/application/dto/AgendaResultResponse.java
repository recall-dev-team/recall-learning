package com.recall.meeting.application.dto;

/**
 * 토론 결과 저장 결과.
 *
 * @param criterionChanged 이 안건의 토론 결과로 O 기준을 바꿨는지
 * @param criterion        저장한 뒤 문제의 O 기준
 */
public record AgendaResultResponse(Long questionId, String conclusion, boolean criterionChanged, String criterion) {
}
