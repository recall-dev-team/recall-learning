package com.recall.problemset.infrastructure;

import com.recall.problemset.domain.ProblemSet;
import com.recall.problemset.domain.ProblemSetRepository;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ProblemSetJpaRepository extends JpaRepository<ProblemSet, Long>, ProblemSetRepository {

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ps from ProblemSet ps where ps.id = :id")
    Optional<ProblemSet> findByIdForUpdate(@Param("id") Long id);
}
