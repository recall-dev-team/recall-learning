package com.recall.meeting.application.dto;

/**
 * 오류의 {@code details} 항목: 그 오류에 걸린 문제. {@code QUESTION_ALREADY_IN_RANGE}, {@code QUESTION_NOT_IN_RANGE},
 * {@code CRITERION_CHANGED_IN_AGENDA}, {@code AGENDA_RESULT_MISSING}이 씁니다.
 */
public record QuestionIdDetail(Long questionId) {
}
