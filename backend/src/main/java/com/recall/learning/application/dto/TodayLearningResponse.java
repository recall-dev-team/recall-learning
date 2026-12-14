package com.recall.learning.application.dto;

import com.recall.learning.domain.ReviewReason;
import java.time.LocalDate;
import java.util.List;

/**
 * 오늘의 학습 응답입니다 ({@code GET /api/learning/today}, docs/API_SPEC.md "개인 학습"). 요청할 때마다 계산합니다.
 *
 * @param date 한국 시간 기준 오늘
 * @param meeting 진행 중인 모임. 없으면 null
 * @param newLearning 현재 범위의 새 학습. 진행 중인 모임이 없으면 null
 * @param carryOver 이전 범위에서 한 번도 풀지 않은 문제
 * @param review 복습 예정일이 오늘이거나 지난 문제
 * @param unfinishedAttempts 답안은 냈지만 채점하지 않은 풀이(제출 순서)
 */
public record TodayLearningResponse(LocalDate date, Meeting meeting, NewLearning newLearning, CarryOver carryOver,
                                    Review review, List<UnfinishedAttempt> unfinishedAttempts) {

    /** @param daysLeft 모임일 − 오늘. 0 이하이면 모임 당일이거나 지난 것 */
    public record Meeting(Long id, String title, LocalDate meetingDate, long daysLeft) {
    }

    /**
     * @param remaining 현재 범위에서 아직 풀지 않은 문제 수(지금 시점)
     * @param recommendedToday 오늘 권장량. 하루 동안 바뀌지 않으며, 남은 일수가 0 이하이면 null
     * @param doneToday 오늘 풀기 시작한 범위 문제 수
     * @param items 아직 안 푼 문제를 범위 순서대로
     */
    public record NewLearning(int remaining, Integer recommendedToday, int doneToday, List<NewItem> items) {
    }

    /** @param order 문제집 안 번호({@code question.order_no}). 범위 안 순서가 아닙니다 */
    public record NewItem(Long questionId, String problemSetTitle, int order) {
    }

    /** @param remaining 이전 범위에서 아직 한 번도 풀지 않은 문제 수 */
    public record CarryOver(int remaining, List<CarryOverItem> items) {
    }

    public record CarryOverItem(Long questionId, String problemSetTitle, String meetingTitle) {
    }

    /**
     * @param dueCount 복습할 문제 전체 수(채점 전 풀이가 있는 문제 제외)
     * @param limit 한 번에 보여 주는 최대 개수
     * @param items 확신 오답 → 예정일이 오래된 순 → 문제 id 순
     */
    public record Review(long dueCount, int limit, List<ReviewItem> items) {
    }

    public record ReviewItem(Long questionId, ReviewReason reason, LocalDate dueDate) {
    }

    public record UnfinishedAttempt(Long attemptId, Long questionId) {
    }
}
