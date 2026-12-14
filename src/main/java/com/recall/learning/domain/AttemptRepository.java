package com.recall.learning.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AttemptRepository {

    Attempt save(Attempt attempt);

    Optional<Attempt> findById(Long id);

    /** 그 사용자의 그 문제에서 채점하지 않은 풀이(open_flag = 1). 없으면 empty. */
    Optional<Attempt> findOpenAttempt(Long userId, Long questionId);

    /** 그 사용자가 그 문제를 한 번이라도 제출했는지. 아니면 다음 제출이 첫 풀이입니다. */
    boolean existsByUserIdAndQuestionId(Long userId, Long questionId);

    /**
     * {@code userIds}의 첫 풀이 중 채점 완료만 문제별로 집계합니다. 푼 사람이 없는 문제는 결과에 없습니다.
     * answer 같은 TEXT 컬럼은 읽지 않습니다.
     */
    List<FirstAttemptCount> aggregateGradedFirstAttempts(Collection<Long> questionIds, Collection<Long> userIds);

    /** {@code userIds}의 첫 풀이 채점 완료 수를 사용자별로 셉니다. 한 건도 없는 사용자는 결과에 없습니다. */
    List<MemberCompletedCount> countGradedFirstAttemptsByUser(Collection<Long> questionIds, Collection<Long> userIds);

    /** {@code userIds}의 그 문제 첫 풀이 중 채점 완료만. 순서는 정하지 않습니다. */
    List<GradedFirstAnswer> findGradedFirstAnswers(Long questionId, Collection<Long> userIds);

    /** 그 문제들에 제출 기록이 하나라도 있는지(채점 전·탈퇴자 포함). */
    boolean existsByQuestionIdIn(Collection<Long> questionIds);

    /** 그 사용자가 {@code questionIds} 중 풀기 시작한 문제와 첫 답안을 낸 시각. 한 번도 풀지 않은 문제는 결과에 없습니다. */
    List<FirstAttemptStart> findFirstAttemptStarts(Long userId, Collection<Long> questionIds);

    /** 그 사용자의 채점하지 않은 풀이를 제출 순서로. */
    List<OpenAttemptSummary> findOpenAttemptSummaries(Long userId);
}
