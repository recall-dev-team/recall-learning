package com.recall.user.presentation;

import com.recall.user.application.dto.TokenIssueResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;

/**
 * Refresh Token 쿠키를 만듭니다 (docs/API_SPEC.md "인증").
 *
 * <p>HttpOnly라 자바스크립트가 읽을 수 없고(XSS로 탈취되지 않음), {@code Path=/api/auth}라 refresh·logout 요청에만 붙습니다.
 */
final class RefreshTokenCookies {

    static final String NAME = "refresh_token";
    static final String PATH = "/api/auth";

    private RefreshTokenCookies() {
    }

    static ResponseCookie issue(TokenIssueResult tokens, HttpServletRequest request) {
        return ResponseCookie.from(NAME, tokens.refreshToken())
                .httpOnly(true)
                // HTTPS 요청이면 Secure. Nginx 뒤에서는 server.forward-headers-strategy=framework가 X-Forwarded-Proto로 HTTPS를 알아본다
                .secure(request.isSecure())
                .path(PATH)
                .sameSite("Lax")
                .maxAge(tokens.refreshTokenValidity())
                .build();
    }

    /** 로그아웃 때 쿠키를 지웁니다. 브라우저는 이름·{@code Path}가 같은 쿠키를 {@code Max-Age=0}으로 덮어써야 지웁니다. */
    static ResponseCookie expire(HttpServletRequest request) {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .secure(request.isSecure())
                .path(PATH)
                .sameSite("Lax")
                .maxAge(0)
                .build();
    }
}
