package com.recall.meeting.application.dto;

import com.recall.meeting.domain.MeetingStatus;
import java.time.LocalDate;
import java.util.List;

/**
 * 모임과 범위 요약. 모임 만들기(201), 진행 중인 모임 조회, 모임 변경이 같은 모양을 씁니다.
 *
 * @param problemSets 범위에 든 문제집. 범위에 처음 나오는 순서
 */
public record MeetingResponse(Long id, String title, LocalDate meetingDate, MeetingStatus status,
                              List<RangeProblemSet> problemSets, int totalQuestions) {

    /** @param questionCount 그 문제집에서 범위에 든 문제 수 */
    public record RangeProblemSet(Long id, String title, int questionCount) {
    }
}
