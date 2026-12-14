package com.recall.study.application.dto;

/**
 * 사용자가 속한 스터디와 역할입니다. {@code GET /api/users/me}의 {@code study}를 채울 때 씁니다
 * ({@link com.recall.study.application.StudyAccessReader#currentMembership}).
 *
 * @param role {@code StudyRole}의 이름({@code LEADER}, {@code MEMBER}). 다른 도메인에 study의 enum을 노출하지 않으려고 문자열로 담습니다.
 */
public record MembershipInfo(Long studyId, String studyName, String role) {
}
