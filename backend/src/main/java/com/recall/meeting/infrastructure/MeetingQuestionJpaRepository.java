package com.recall.meeting.infrastructure;

import com.recall.meeting.domain.MeetingQuestion;
import com.recall.meeting.domain.MeetingQuestionRepository;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MeetingQuestionJpaRepository extends JpaRepository<MeetingQuestion, Long>, MeetingQuestionRepository {

    @Override
    @Query("""
            select mq.questionId from MeetingQuestion mq
            where mq.meeting.id = :meetingId
            order by mq.orderNo
            """)
    List<Long> findQuestionIdsByMeetingId(@Param("meetingId") Long meetingId);

    /** 스터디당 진행 중인 모임은 하나뿐이라 완료 시각 순서가 만든 순서와 같습니다. 같은 시각이면 id로 정합니다. */
    @Override
    @Query("""
            select mq from MeetingQuestion mq
            join fetch mq.meeting m
            where m.studyId = :studyId
              and m.status = com.recall.meeting.domain.MeetingStatus.COMPLETED
            order by m.completedAt, m.id, mq.orderNo
            """)
    List<MeetingQuestion> findCompletedRangesWithMeetingByStudyId(@Param("studyId") Long studyId);

    @Override
    @Query("""
            select count(mq) > 0 from MeetingQuestion mq
            where mq.meeting.studyId = :studyId
              and mq.questionId = :questionId
            """)
    boolean existsInStudyRange(@Param("studyId") Long studyId, @Param("questionId") Long questionId);

    @Override
    @Query("""
            select mq.questionId from MeetingQuestion mq
            where mq.questionId in :questionIds
            """)
    List<Long> findQuestionIdsInAnyRange(@Param("questionIds") Collection<Long> questionIds);

    /**
     * 한 문장으로 바로 지웁니다. 파생 삭제(Entity를 불러 하나씩 remove)는 flush 때까지 DELETE가 미뤄져, 이어서 넣는 새 줄이
     * 고유 제약 (question_id), (meeting_id, order_no)에 걸립니다. MeetingQuestion에는 {@code @Version}이 없어 벌크 삭제로
     * 놓치는 충돌이 없습니다.
     */
    @Override
    @Modifying(flushAutomatically = true)
    @Query("delete from MeetingQuestion mq where mq.meeting.id = :meetingId")
    void deleteByMeetingId(@Param("meetingId") Long meetingId);
}
