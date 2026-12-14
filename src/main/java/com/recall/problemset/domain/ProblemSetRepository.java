package com.recall.problemset.domain;

import java.util.List;
import java.util.Optional;

public interface ProblemSetRepository {

    ProblemSet save(ProblemSet problemSet);

    Optional<ProblemSet> findById(Long id);

    /**
     * 문제집 행을 쓰기 잠금({@code SELECT ... FOR UPDATE})으로 읽습니다. 삭제할 때 씁니다. 모임이 같은 문제집을 사용 중으로
     * 표시하는 갱신과 순서를 정해, 확인한 {@code inUse}가 지우는 동안 바뀌지 않게 합니다.
     */
    Optional<ProblemSet> findByIdForUpdate(Long id);

    void delete(ProblemSet problemSet);

    List<ProblemSet> findAllById(Iterable<Long> ids);

    /** 스터디 보관함의 문제집. 최근에 올린 것부터 돌려줍니다. */
    List<ProblemSet> findAllByStudyIdOrderByIdDesc(Long studyId);
}
