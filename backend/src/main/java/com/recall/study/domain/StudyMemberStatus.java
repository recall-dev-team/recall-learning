package com.recall.study.domain;

/** 구성원 상태. 탈퇴해도 행은 지우지 않고 {@code LEFT}로 남깁니다. */
public enum StudyMemberStatus {
    ACTIVE,
    LEFT
}
