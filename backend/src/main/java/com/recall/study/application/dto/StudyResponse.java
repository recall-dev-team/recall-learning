package com.recall.study.application.dto;

import com.recall.study.domain.StudyRole;

/** 스터디 만들기 응답 ({@code POST /api/studies}). 만든 사람은 스터디장이라 초대 코드를 함께 돌려줍니다. */
public record StudyResponse(Long id, String name, String inviteCode, StudyRole role) {
}
