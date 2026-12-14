package com.recall.user.application.dto;

import com.recall.study.application.dto.MembershipInfo;
import com.recall.user.domain.User;
import java.util.Locale;

/**
 * {@code GET /api/users/me}의 응답입니다 (docs/API_SPEC.md "GET /api/users/me").
 *
 * @param provider 로그인 제공자 소문자 이름(예: {@code "google"}, 개발용은 {@code "dev"})
 * @param study 소속 스터디. 없으면 {@code null}이고, 화면은 이 값으로 "스터디 만들기/가입" 화면을 보여 줍니다
 */
public record MeResponse(Long id, String nickname, String provider, Study study) {

    /** 소속 스터디와 역할({@code LEADER}, {@code MEMBER}). */
    public record Study(Long id, String name, String role) {
    }

    public static MeResponse of(User user, MembershipInfo membership) {
        Study study = membership == null
                ? null
                : new Study(membership.studyId(), membership.studyName(), membership.role());
        return new MeResponse(user.getId(), user.getNickname(),
                user.getProvider().name().toLowerCase(Locale.ROOT), study);
    }
}
