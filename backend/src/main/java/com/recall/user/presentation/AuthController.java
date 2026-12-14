package com.recall.user.presentation;

import com.recall.user.application.AuthService;
import com.recall.user.application.dto.TokenResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Access Token 재발급과 로그아웃입니다 (docs/API_SPEC.md §2 "POST /api/auth/refresh", "POST /api/auth/logout").
 *
 * <p>Refresh Token은 {@code Path=/api/auth} 쿠키라 이 두 요청에만 붙습니다.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** 보안 설정에서 열어 둔 경로입니다. Access Token 대신 Refresh Token 쿠키로 확인합니다. */
    @PostMapping("/refresh")
    public TokenResponse refresh(
            @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken) {
        return authService.refresh(refreshToken);
    }

    /** 로그인이 필요합니다. DB의 Refresh Token을 지우고 쿠키를 만료시킵니다. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal Long userId,
            @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken,
            HttpServletRequest request) {
        authService.logout(userId, refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, RefreshTokenCookies.expire(request).toString())
                .build();
    }
}
