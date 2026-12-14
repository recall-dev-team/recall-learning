package com.recall.learning.infrastructure;

import com.recall.learning.domain.Attempt;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.FirstAttemptCount;
import com.recall.learning.domain.FirstAttemptStart;
import com.recall.learning.domain.GradedFirstAnswer;
import com.recall.learning.domain.MemberCompletedCount;
import com.recall.learning.domain.OpenAttemptSummary;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface AttemptJpaRepository extends JpaRepository<Attempt, Long>, AttemptRepository {

    @Override
    @Query("""
            select a from Attempt a
            where a.userId = :userId and a.questionId = :questionId and a.openFlag = 1
            """)
    Optional<Attempt> findOpenAttempt(@Param("userId") Long userId, @Param("questionId") Long questionId);

    @Override
    @Query("""
            select new com.recall.learning.domain.FirstAttemptCount(
                a.questionId,
                count(a),
                sum(case when a.result = com.recall.learning.domain.GradeResult.O then 1 else 0 end),
                sum(case when a.result = com.recall.learning.domain.GradeResult.X then 1 else 0 end),
                sum(case when a.result = com.recall.learning.domain.GradeResult.X
                          and a.confidence = com.recall.learning.domain.Confidence.CONFIDENT then 1 else 0 end))
            from Attempt a
            where a.questionId in :questionIds
              and a.userId in :userIds
              and a.firstFlag = 1
              and a.status = com.recall.learning.domain.AttemptStatus.GRADED
            group by a.questionId
            """)
    List<FirstAttemptCount> aggregateGradedFirstAttempts(@Param("questionIds") Collection<Long> questionIds,
            @Param("userIds") Collection<Long> userIds);

    @Override
    @Query("""
            select new com.recall.learning.domain.MemberCompletedCount(a.userId, count(a))
            from Attempt a
            where a.questionId in :questionIds
              and a.userId in :userIds
              and a.firstFlag = 1
              and a.status = com.recall.learning.domain.AttemptStatus.GRADED
            group by a.userId
            """)
    List<MemberCompletedCount> countGradedFirstAttemptsByUser(@Param("questionIds") Collection<Long> questionIds,
            @Param("userIds") Collection<Long> userIds);

    @Override
    @Query("""
            select new com.recall.learning.domain.GradedFirstAnswer(
                a.userId, a.answer, a.confidence, a.result, a.criterionSnapshot)
            from Attempt a
            where a.questionId = :questionId
              and a.userId in :userIds
              and a.firstFlag = 1
              and a.status = com.recall.learning.domain.AttemptStatus.GRADED
            """)
    List<GradedFirstAnswer> findGradedFirstAnswers(@Param("questionId") Long questionId,
            @Param("userIds") Collection<Long> userIds);

    @Override
    @Query("""
            select new com.recall.learning.domain.FirstAttemptStart(a.questionId, a.createdAt)
            from Attempt a
            where a.userId = :userId and a.questionId in :questionIds and a.firstFlag = 1
            """)
    List<FirstAttemptStart> findFirstAttemptStarts(@Param("userId") Long userId,
            @Param("questionIds") Collection<Long> questionIds);

    @Override
    @Query("""
            select new com.recall.learning.domain.OpenAttemptSummary(a.id, a.questionId)
            from Attempt a
            where a.userId = :userId and a.openFlag = 1
            order by a.id
            """)
    List<OpenAttemptSummary> findOpenAttemptSummaries(@Param("userId") Long userId);
}
