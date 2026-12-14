package com.recall.meeting.domain;

import java.util.Collection;
import java.util.List;

public interface MeetingQuestionRepository {

    MeetingQuestion save(MeetingQuestion meetingQuestion);

    /** 모임 범위의 문제 id를 범위 순서({@code orderNo})로. */
    List<Long> findQuestionIdsByMeetingId(Long meetingId);

    /**
     * 스터디의 완료된 모임들의 범위 줄을 모임과 함께. 완료 순서(오래된 모임부터), 모임 안에서는 범위 순서입니다.
     * 모임 제목을 쓰므로 모임을 함께 가져와(join fetch) 트랜잭션 밖에서도 읽을 수 있습니다.
     */
    List<MeetingQuestion> findCompletedRangesWithMeetingByStudyId(Long studyId);

    /** 문제가 그 스터디의 어떤 모임(진행 중·완료) 범위에 들어 있는지. */
    boolean existsInStudyRange(Long studyId, Long questionId);

    /** {@code questionIds} 중 어느 모임(진행 중·완료)의 범위에든 들어 있는 문제 id. 순서는 정하지 않습니다. */
    List<Long> findQuestionIdsInAnyRange(Collection<Long> questionIds);

    /** 모임의 범위 줄을 모두 지웁니다. 범위를 통째로 바꿀 때 새 줄을 넣기 전에 부릅니다. */
    void deleteByMeetingId(Long meetingId);
}
