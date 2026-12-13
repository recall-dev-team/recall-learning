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
     * @param criterionChanged 이 안건의 토론 결과로 O 기준을 바꿨는지
     * @param criterion        문제의 지금 O 기준
     */
    public record Result(String conclusion, boolean criterionChanged, String criterion) {
    }
}
