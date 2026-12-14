package com.recall.user.domain;

/**
 * 로그인 제공자입니다 (docs/ERD.md, docs/DOMAIN_RULES.md "회원"). {@code DEV}는 local 프로필의 시드·개발용 사용자로, {@code /dev/login}으로만 로그인합니다.
 */
public enum Provider {
    GOOGLE,
    NAVER,
    KAKAO,
    DEV
}
