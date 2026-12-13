package com.recall.user.presentation;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

/**
 * 소셜 로그인 실패 처리: 프론트엔드의 로그인 화면으로 {@code ?error}를 붙여 보냅니다 (docs/API_SPEC.md "인증").
 *
 * <p>사용자가 동의를 취소했거나, OAuth 진행 쿠키가 없거나(만료·다른 브라우저), {@code state}가 다르거나, 제공자 응답이 이상한
 * 경우입니다. 실패 이유는 주소에 넣지 않고 로그로만 남깁니다. 진행 쿠키는 Spring이 돌아온 요청을 처리하면서 이미 지웁니다.
 */
@Slf4j
@Component
public class OAuth2FailureHandler implements AuthenticationFailureHandler {

    /** 프론트엔드 로그인 화면. */
    static final String FAILURE_PATH = "/login?error";

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        log.info("소셜 로그인 실패: {}", exception.getMessage());
        response.sendRedirect(FAILURE_PATH);
    }
}
