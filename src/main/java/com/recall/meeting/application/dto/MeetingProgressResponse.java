package com.recall.meeting.application.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 모임의 학습 현황. 구성원별 진행률만 보여 주고, 누가 무엇을 틀렸는지는 넣지 않습니다.
 *
 * @param daysLeft 모임일 − 오늘. 0 이하이면 모임 당일이거나 지난 것
 * @param members  활동 중인 구성원(가입 순서). 요청한 사람도 들어 있습니다
 */
public record MeetingProgressResponse(Long meetingId, LocalDate meetingDate, long daysLeft, int totalQuestions,
                                      Me me, List<Member> members) {

    /**
     * @param completed    범위 문제 중 첫 풀이 채점을 끝낸 수
     * @param remainingNew 범위 문제 수 − {@code completed}
     */
    public record Me(int completed, int remainingNew) {
    }

    /** @param rate {@code completed} ÷ 범위 문제 수 */
    public record Member(String nickname, int completed, double rate) {
    }
}
