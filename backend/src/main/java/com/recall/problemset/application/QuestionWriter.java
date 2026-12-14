package com.recall.problemset.application;

import com.recall.problemset.domain.QuestionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * meeting에 제공하는 problemset 계약: O 기준 변경 (docs/CONVENTIONS.md "도메인 간 계약").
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
     * 문제의 O 기준을 {@code newCriterion}으로 바꿉니다. 없는 문제면 아무것도 하지 않습니다.
     *
     * <p>계약은 결과가 없을 때 예외를 던지지 않으므로(docs/CONVENTIONS.md "도메인 간 계약") 바꿨는지를 돌려줍니다. 부르는 쪽은
     * 문제가 있는지 먼저 확인하고 부르므로 정상 흐름에서는 항상 {@code true}입니다.
     *
     * @return 바꿨으면 {@code true}, 없는 문제면 {@code false}
     */
    @Transactional
    public boolean changeCriterion(Long questionId, String newCriterion) {
        return questionRepository.findWithProblemSetById(questionId)
                .map(question -> {
                    question.changeCriterion(newCriterion);
                    return true;
                })
                .orElse(false);
    }
}
