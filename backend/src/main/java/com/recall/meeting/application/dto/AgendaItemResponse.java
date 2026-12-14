package com.recall.meeting.application.dto;

import com.recall.meeting.domain.CandidateReason;
import java.util.List;

/**
 * 안건 하나.
 *
 * @param snapshot 확정할 때의 통계
 * @param result   토론 결과. 저장하기 전이면 null
 */
public record AgendaItemResponse(Long questionId, Snapshot snapshot, Result result) {

    public record Snapshot(int firstAttempts, double correctRate, int confidentWrong, List<CandidateReason> reasons) {
    }

    /**
     * O 기준은 넣지 않습니다. 안건은 구성원 누구나 보는데, 기준은 답안을 제출한 응답에서 처음 보여 주기 때문입니다
     * (docs/DOMAIN_RULES.md "개인 학습"). 결론은 토론 기록이라 함께 공유합니다.
     *
     * @param criterionChanged 이 안건의 토론 결과로 O 기준을 바꿨는지
     */
    public record Result(String conclusion, boolean criterionChanged) {
    }
}
