package com.recall.study.application.dto;

import com.recall.study.domain.StudyRole;

/** 스터디 구성원 한 명. 닉네임을 찾지 못하면 {@code nickname}은 null입니다. */
public record MemberResponse(String nickname, StudyRole role) {
}
