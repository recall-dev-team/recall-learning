package com.recall.study.application.dto;

import java.util.List;

/**
 * 스터디 정보와 활동 중인 구성원 ({@code GET /api/studies/{studyId}}, {@code POST /api/studies/join}).
 *
 * @param inviteCode 스터디장에게만 내려주고 구성원에게는 null
 * @param members 활동 중인 구성원, 가입 순서
 */
public record StudyDetailResponse(Long id, String name, String inviteCode, List<MemberResponse> members) {
}
