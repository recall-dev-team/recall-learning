package com.recall.problemset.application;

import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.problemset.domain.ProblemSet;
import com.recall.problemset.domain.Question;
import com.recall.problemset.domain.QuestionRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 다른 도메인에 제공하는 problemset 계약: 문제 읽기 (docs/CONVENTIONS.md "도메인 간 계약").
 *
 * <p>learning(오늘의 학습)과 meeting(토론 후보, 모임 범위 지정)이 부릅니다.
 *
 * <p>공통 규칙: 권한은 부르는 쪽이 먼저 확인하고, 이 계약은 다시 확인하지 않습니다. 새 트랜잭션을 열지 않고
 * 부르는 쪽 트랜잭션에 참여합니다. 결과가 없으면 예외 대신 {@link Optional#empty()} 또는 빈 목록을 돌려줍니다.
 * 문제집 정보(스터디, 제목)는 조회할 때 함께 불러오므로 트랜잭션 밖에서 불러도 지연 로딩 오류가 나지 않습니다.
 */
@Component
public class QuestionReader {

    private final QuestionRepository questionRepository;

    public QuestionReader(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    /** 문제 하나. 없으면 {@link Optional#empty()}입니다. */
    public Optional<QuestionInfo> getQuestion(Long questionId) {
        if (questionId == null) {
            return Optional.empty();
        }
        return questionRepository.findWithProblemSetById(questionId).map(QuestionReader::toInfo);
    }

    /**
     * 여러 문제를 요청 순서대로 돌려줍니다. 없는 id는 예외 없이 결과에서 빠지므로, 부르는 쪽은 돌려받은 개수가 요청보다 적으면
     * 없는 문제가 섞였다고 판단합니다.
     */
    public List<QuestionInfo> getQuestions(List<Long> questionIds) {
        List<Long> ids = questionIds.stream().filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Question> found = questionRepository.findAllWithProblemSetByIdIn(ids).stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        // DB는 순서를 보장하지 않으므로 요청 순서대로 다시 맞춘다
        return ids.stream()
                .map(found::get)
                .filter(Objects::nonNull)
                .map(QuestionReader::toInfo)
                .toList();
    }

    /** 문제집 안의 문제를 문제집 안 순서대로 돌려줍니다. 없는 문제집이면 빈 목록입니다. */
    public List<QuestionInfo> questionsOf(Long problemSetId) {
        if (problemSetId == null) {
            return List.of();
        }
        return questionRepository.findAllWithProblemSetByProblemSetId(problemSetId).stream()
                .map(QuestionReader::toInfo)
                .toList();
    }

    private static QuestionInfo toInfo(Question question) {
        ProblemSet problemSet = question.getProblemSet();
        return new QuestionInfo(question.getId(), problemSet.getStudyId(), problemSet.getId(), problemSet.getTitle(),
                question.getOrderNo(), question.getContent(), question.getModelAnswer(), question.getCriterion());
    }
}
