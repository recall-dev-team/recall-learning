package com.recall.meeting.application.dto;

import com.recall.meeting.domain.MeetingStatus;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 모임 완료 결과.
 *
 * @param rescheduled 안건 문제마다 다음 복습일을 당긴 인원. 0명인 문제도 넣습니다
 */
public record CompleteMeetingResponse(Long meetingId, MeetingStatus status, OffsetDateTime completedAt,
                                      List<Rescheduled> rescheduled) {

    public record Rescheduled(Long questionId, int affectedMembers) {
    }
}
