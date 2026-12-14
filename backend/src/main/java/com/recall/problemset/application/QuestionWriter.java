package com.recall.problemset.application;

import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.problemset.domain.QuestionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * meeting에 제공하는 problemset 계약: O 기준 변경 (docs/ARCHITECTURE.md §6).
 *
 * <p>공통 규칙: 권한은 부르는 쪽이 먼저 확인하고, 이 계약은 다시 확인하지 않습니다. 새 트랜잭션을 열지 않고
 * 부르는 쪽 트랜잭션(토론 결과 저장)에 참여합니다. 트랜잭션 없이 불려도 변경이 사라지지 않도록 {@code REQUIRED}로 둡니다.
 */
@Component
public class QuestionWriter {

    private final QuestionRepository questionRepository;

    public QuestionWriter(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    /**
     * 문제의 O 기준을 {@code newCriterion}으로 바꿉니다.
     *
     * @throws BusinessException 없는 문제면 404 {@code NOT_FOUND}. 부르는 쪽은 범위에 든 문제로만 부르므로 정상 흐름에서는 나지 않습니다
     */
    @Transactional
    public void changeCriterion(Long questionId, String newCriterion) {
        questionRepository.findWithProblemSetById(questionId)
                .orElseThrow(() -> new BusinessException(GlobalErrorCode.NOT_FOUND))
                .changeCriterion(newCriterion);
    }
}
