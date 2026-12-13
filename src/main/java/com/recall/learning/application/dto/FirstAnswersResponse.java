package com.recall.learning.application.dto;

import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import java.util.List;

/**
 * 첫 답변 비교 응답입니다 ({@code GET /api/learning/questions/{questionId}/first-answers}).
 *
 * @param currentCriterion 지금의 O 기준
 * @param answers 순서를 섞은 답. 이름, 사용자 id, 제출 시각은 넣지 않습니다
 */
public record FirstAnswersResponse(Long questionId, String currentCriterion, List<Answer> answers) {

    /**
     * @param criterionAtThatTime 그 풀이를 낼 때의 O 기준
     * @param mine 요청한 사람의 답이면 true
     */
    public record Answer(String answer, Confidence confidence, GradeResult result, String criterionAtThatTime,
                         boolean mine) {
    }
}
