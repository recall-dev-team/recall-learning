package com.recall.learning.application.dto;

/**
 * 문제 하나의 첫 풀이 집계입니다 ({@link com.recall.learning.application.LearningStatReader#firstAttemptStats}).
 * 활동 중인(ACTIVE) 구성원의 기록만 셉니다.
 *
 * <p>정답률과 토론 후보 사유는 담지 않습니다. 부르는 쪽(meeting)이 이 값으로 계산합니다.
 *
 * @param confidentWrong 확신했지만 틀린 첫 풀이 수
 */
public record FirstAttemptStatInfo(Long questionId, int firstAttempts, int oCount, int xCount, int confidentWrong) {
}
