package com.recall.user.presentation;

import com.recall.user.application.AuthService;
import com.recall.user.application.dto.DevLoginRequest;
import com.recall.user.application.dto.TokenIssueResult;
import com.recall.user.application.dto.TokenResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개발·시연용 로그인입니다 (docs/API_SPEC.md §2 "POST /dev/login").
 *
 * <p>local 프로필에서만 빈이 만들어집니다. 배포 환경에는 이 컨트롤러가 없고, 보안 설정도 {@code /dev/**}를 열지 않아 401이 됩니다.
 * OAuth 로그인과 똑같이 Access Token은 본문으로, Refresh Token은 쿠키로 줍니다.
 */
@RestController
@Profile("local")
public class DevLoginController {

    private final AuthService authService;

    public DevLoginController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/dev/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody DevLoginRequest request,
                                               HttpServletRequest httpRequest) {
        TokenIssueResult tokens = authService.devLogin(request.userId());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, RefreshTokenCookies.issue(tokens, httpRequest).toString())
                .body(TokenResponse.from(tokens));
    }
}
