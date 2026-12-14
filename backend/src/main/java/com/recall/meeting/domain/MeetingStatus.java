package com.recall.meeting.domain;

/** 모임 상태. 진행 중인 모임은 스터디당 하나뿐이고, 완료하면 이전 범위가 됩니다. */
public enum MeetingStatus {
    IN_PROGRESS,
    COMPLETED
}
