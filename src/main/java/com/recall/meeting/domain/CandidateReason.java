package com.recall.meeting.domain;

/** 토론 후보로 볼 사유입니다. 기준은 {@link DiscussionRule}에 있습니다. */
public enum CandidateReason {
    CONFIDENT_WRONG,
    SPLIT,
    LOW_CORRECT_RATE
}
