package com.recall.user.application.dto;

import java.time.Duration;

/**
 * 로그인으로 토큰을 발급한 결과입니다(같은 도메인 안의 Service 결과, docs/CONVENTIONS.md "이름"). Access Token은 응답 본문으로,
 * Refresh Token 원문은 쿠키로 보냅니다. 응답 본문에 Refresh Token이 섞이지 않도록 {@link TokenResponse}와 나눕니다.
 *
 * @param accessTokenExpiresIn Access Token 수명(초). 응답의 {@code expiresIn}
 * @param refreshToken Refresh Token 원문. DB에는 해시만 있으므로 이 값은 쿠키로만 나갑니다
 * @param refreshTokenValidity 쿠키 {@code Max-Age}
 */
public record TokenIssueResult(String accessToken, long accessTokenExpiresIn, String refreshToken,
                               Duration refreshTokenValidity) {
}
