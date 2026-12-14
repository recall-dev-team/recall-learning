package com.recall.meeting.domain;

import java.util.Collection;
import java.util.List;

public interface AgendaItemRepository {

    AgendaItem save(AgendaItem agendaItem);

    /** 모임의 안건. 순서는 정하지 않습니다(응답 순서는 서비스가 범위 순서로 맞춤). */
    List<AgendaItem> findByMeetingId(Long meetingId);

    void deleteAll(Iterable<? extends AgendaItem> agendaItems);

    /** {@code questionIds} 중 안건에 든 것. */
    List<AgendaItem> findByMeetingIdAndQuestionIdIn(Long meetingId, Collection<Long> questionIds);
}
