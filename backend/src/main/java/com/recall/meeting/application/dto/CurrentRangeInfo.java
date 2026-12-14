package com.recall.meeting.application.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 진행 중인 모임과 그 학습 범위입니다 ({@link com.recall.meeting.application.OpenRangeReader#currentRange}).
 *
 * @param meetingTitle 오늘의 학습 응답의 {@code meeting.title}에 씁니다
 * @param questionIds  범위에 든 문제 id. 범위 순서
 */
public record CurrentRangeInfo(Long meetingId, String meetingTitle, LocalDate meetingDate, List<Long> questionIds) {
}
