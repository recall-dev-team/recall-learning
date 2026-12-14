package com.recall.study.infrastructure;

import com.recall.study.domain.StudyMember;
import com.recall.study.domain.StudyMemberRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface StudyMemberJpaRepository extends JpaRepository<StudyMember, Long>, StudyMemberRepository {

    @Override
    @Query("""
            select sm from StudyMember sm
            join fetch sm.study
            where sm.userId = :userId
              and sm.status = com.recall.study.domain.StudyMemberStatus.ACTIVE
            """)
    Optional<StudyMember> findActiveWithStudyByUserId(@Param("userId") Long userId);

    @Override
    @Query("""
            select sm.userId from StudyMember sm
            where sm.study.id = :studyId
              and sm.status = com.recall.study.domain.StudyMemberStatus.ACTIVE
            order by sm.id
            """)
    List<Long> findActiveUserIdsByStudyId(@Param("studyId") Long studyId);

    @Override
    @Query("""
            select sm from StudyMember sm
            where sm.study.id = :studyId
              and sm.status = com.recall.study.domain.StudyMemberStatus.ACTIVE
            order by sm.id
            """)
    List<StudyMember> findActiveByStudyId(@Param("studyId") Long studyId);
}
