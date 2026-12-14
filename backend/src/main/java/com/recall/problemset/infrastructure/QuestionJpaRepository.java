package com.recall.problemset.infrastructure;

import com.recall.problemset.domain.Question;
import com.recall.problemset.domain.QuestionCount;
import com.recall.problemset.domain.QuestionRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface QuestionJpaRepository extends JpaRepository<Question, Long>, QuestionRepository {

    @Override
    @Query("select q from Question q join fetch q.problemSet where q.id = :id")
    Optional<Question> findWithProblemSetById(@Param("id") Long id);

    @Override
    @Query("select q from Question q join fetch q.problemSet where q.id in :ids")
    List<Question> findAllWithProblemSetByIdIn(@Param("ids") Collection<Long> ids);

    @Override
    @Query("select q from Question q join fetch q.problemSet ps where ps.id = :problemSetId order by q.orderNo")
    List<Question> findAllWithProblemSetByProblemSetId(@Param("problemSetId") Long problemSetId);

    @Override
    @Query("select new com.recall.problemset.domain.QuestionCount(q.problemSet.id, count(q)) from Question q"
            + " where q.problemSet.id in :problemSetIds group by q.problemSet.id")
    List<QuestionCount> countByProblemSetIds(@Param("problemSetIds") Collection<Long> problemSetIds);

    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Question q where q.problemSet.id = :problemSetId")
    int deleteByProblemSetId(@Param("problemSetId") Long problemSetId);
}
