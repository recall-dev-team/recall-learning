package com.recall.learning.infrastructure;

import com.recall.learning.domain.ReviewState;
import com.recall.learning.domain.ReviewStateRepository;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ReviewStateJpaRepository extends JpaRepository<ReviewState, Long>, ReviewStateRepository {

    @Override
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select r from ReviewState r where r.userId = :userId and r.questionId = :questionId")
    Optional<ReviewState> findForGrading(@Param("userId") Long userId, @Param("questionId") Long questionId);

    /** 예정일이 오늘이거나 지났고 채점 전 풀이가 없는 복습 상태. 정렬과 개수 제한은 {@link #findDue}에서 합니다. */
    String DUE_CONDITION = """
            r.userId = :userId and r.nextReviewDate <= :today
              and not exists (
                select 1 from Attempt a
                where a.userId = r.userId and a.questionId = r.questionId and a.openFlag = 1)
            """;

    @Override
    @Query("select count(r) from ReviewState r where " + DUE_CONDITION)
    long countDue(@Param("userId") Long userId, @Param("today") LocalDate today);

    @Override
    default List<ReviewState> findDue(Long userId, LocalDate today, int limit) {
        return findDuePage(userId, today, PageRequest.of(0, limit));
    }

    @Query("select r from ReviewState r where " + DUE_CONDITION
            + " order by r.lastConfidentWrong desc, r.nextReviewDate asc, r.questionId asc")
    List<ReviewState> findDuePage(@Param("userId") Long userId, @Param("today") LocalDate today, Pageable pageable);
}
