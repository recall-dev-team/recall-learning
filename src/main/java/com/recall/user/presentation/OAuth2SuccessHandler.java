package com.recall.user.presentation;

import com.recall.user.application.OAuthLoginService;
import com.recall.user.application.dto.TokenIssueResult;
import com.recall.user.domain.OAuthProfile;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/**
 * 소셜 로그인 성공 처리 (docs/API_SPEC.md "인증"의 로그인 흐름).
 *
 * <p>Spring Security가 HTTP 요청에서 부르는 입구라 컨트롤러와 같은 presentation에 둡니다. 사용자를 찾거나 만들고 토큰을
 * 발급한 뒤, Refresh Token을 HttpOnly 쿠키로 심고 프론트엔드의 {@code /login/success}로 보냅니다. Access Token은 주소에 붙이지
 * 않습니다. 주소는 브라우저 기록·서버 로그·Referer에 남기 때문입니다. 화면이 {@code POST /api/auth/refresh}로 Access Token을
 * 받습니다.
 */
@Component
public class OAuth2SuccessHandler implements AuthenticationSuccessHandler {

    /** 프론트엔드의 로그인 성공 화면. 같은 주소(Vite proxy, Nginx)라 경로만 씁니다. */
    static final String SUCCESS_PATH = "/login/success";

    private final OAuthLoginService oauthLoginService;

    public OAuth2SuccessHandler(OAuthLoginService oauthLoginService) {
        this.oauthLoginService = oauthLoginService;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        // CustomOAuth2UserService가 제공자 프로필을 OAuthProfile 속성으로 바꿔 두었다
        OAuth2User principal = (OAuth2User) authentication.getPrincipal();
        TokenIssueResult tokens = oauthLoginService.login(OAuthProfile.fromAttributes(principal.getAttributes()));
        response.addHeader(HttpHeaders.SET_COOKIE, RefreshTokenCookies.issue(tokens, request).toString());
        response.sendRedirect(SUCCESS_PATH);
    }
}
