package com.recall.meeting.application.dto;

import com.recall.meeting.domain.CandidateReason;
import java.util.List;

/**
 * 토론 후보 하나. 통계 항목은 {@link QuestionStatResponse}와 같습니다.
 *
 * @param reasons 후보로 볼 사유. 참여 조건만 넘고 사유가 없으면 빈 목록
 */
public record CandidateResponse(Long questionId, String question, int firstAttempts, int oCount, int xCount,
                                double correctRate, int confidentWrong, List<CandidateReason> reasons) {
}
