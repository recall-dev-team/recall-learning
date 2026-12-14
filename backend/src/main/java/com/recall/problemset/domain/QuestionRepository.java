package com.recall.problemset.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 문제 조회는 다른 도메인에 넘길 문제집 정보(스터디, 제목)가 함께 필요하므로 문제집을 함께 불러옵니다(fetch join).
 */
public interface QuestionRepository {

    Question save(Question question);

    Optional<Question> findWithProblemSetById(Long id);

    /** 순서는 보장하지 않습니다. 없는 id는 결과에 없습니다. */
    List<Question> findAllWithProblemSetByIdIn(Collection<Long> ids);

    /** 문제집 안 순서({@code orderNo})대로 돌려줍니다. */
    List<Question> findAllWithProblemSetByProblemSetId(Long problemSetId);

    /** 문제집별 문제 수. 문제가 없는 문제집은 결과에 없습니다. */
    List<QuestionCount> countByProblemSetIds(Collection<Long> problemSetIds);

    /**
     * 문제집의 문제를 한 번에 지웁니다(문제집을 지우기 전에). 지운 행 수를 돌려줍니다. DB에서 바로 지우므로, 지우기 전에 쌓인
     * 변경을 반영하고 끝나면 영속성 컨텍스트를 비웁니다(이미 불러온 문제가 지워진 행을 가리키지 않게).
     */
    int deleteByProblemSetId(Long problemSetId);
}
