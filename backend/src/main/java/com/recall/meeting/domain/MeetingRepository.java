package com.recall.meeting.domain;

import java.util.Optional;

public interface MeetingRepository {

    Meeting save(Meeting meeting);

    Optional<Meeting> findById(Long id);

    /** 스터디의 진행 중인 모임. 고유 제약으로 많아야 하나입니다. */
    Optional<Meeting> findInProgressByStudyId(Long studyId);
}
