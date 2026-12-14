package com.recall.meeting.infrastructure;

import com.recall.meeting.domain.Meeting;
import com.recall.meeting.domain.MeetingRepository;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MeetingJpaRepository extends JpaRepository<Meeting, Long>, MeetingRepository {

    @Override
    @Query("""
            select m from Meeting m
            where m.studyId = :studyId
              and m.status = com.recall.meeting.domain.MeetingStatus.IN_PROGRESS
            """)
    Optional<Meeting> findInProgressByStudyId(@Param("studyId") Long studyId);
}
