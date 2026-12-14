package com.recall.user.application.dto;

/** {@code POST /dev/login}, {@code POST /api/auth/refresh}의 응답입니다 (docs/API_SPEC.md "인증"). */
public record TokenResponse(String accessToken, long expiresIn) {

    public static TokenResponse from(TokenIssueResult tokens) {
        return new TokenResponse(tokens.accessToken(), tokens.accessTokenExpiresIn());
    }
}
