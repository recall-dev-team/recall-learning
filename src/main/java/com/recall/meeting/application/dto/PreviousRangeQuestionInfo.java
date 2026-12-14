package com.recall.meeting.application.dto;

/**
 * 이전 모임 범위에 들었던 문제와 그 모임입니다
 * ({@link com.recall.meeting.application.OpenRangeReader#previousRangeQuestions}).
 *
 * @param meetingTitle 오늘의 학습 응답의 {@code carryOver.items[].meetingTitle}에 씁니다
 */
public record PreviousRangeQuestionInfo(Long questionId, Long meetingId, String meetingTitle) {
}
