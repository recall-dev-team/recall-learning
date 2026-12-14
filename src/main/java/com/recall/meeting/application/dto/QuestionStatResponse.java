package com.recall.meeting.application.dto;

/**
 * 범위 문제 하나의 첫 풀이 통계. 활동 중인 구성원의 첫 풀이 중 채점까지 마친 것만 셉니다.
 *
 * @param question       질문
 * @param correctRate    {@code oCount ÷ firstAttempts}. 첫 풀이가 없으면 0
 * @param confidentWrong 확신했지만 틀린 첫 풀이 수
 */
public record QuestionStatResponse(Long questionId, String question, int firstAttempts, int oCount, int xCount,
                                   double correctRate, int confidentWrong) {
}
