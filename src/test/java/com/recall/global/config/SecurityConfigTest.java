package com.recall.global.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recall.user.application.OAuthLoginService;
import com.recall.user.infrastructure.jwt.JwtAuthenticationEntryPoint;
import com.recall.user.infrastructure.jwt.JwtProvider;
import com.recall.user.infrastructure.oauth.CustomOAuth2UserService;
import com.recall.user.infrastructure.oauth.HttpCookieOAuth2AuthorizationRequestRepository;
import com.recall.user.presentation.OAuth2FailureHandler;
import com.recall.user.presentation.OAuth2SuccessHandler;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보안 설정과 JWT 필터가 함께 동작하는지 확인합니다 (docs/API_SPEC.md "인증").
 *
 * <p>테스트용 Controller로 인증이 필요한 경로와 허용 경로를 만들고, 401 응답이 {@code { code, message, details }} 모양인지 봅니다.
 */
@WebMvcTest(controllers = SecurityConfigTest.TestController.class)
@Import({SecurityConfig.class, JwtProvider.class, JwtAuthenticationEntryPoint.class, ClockConfig.class,
        HttpCookieOAuth2AuthorizationRequestRepository.class, CustomOAuth2UserService.class,
        OAuth2SuccessHandler.class, OAuth2FailureHandler.class, SecurityConfigTest.TestController.class})
class SecurityConfigTest {

    // 소셜 로그인 성공 처리가 부르는 서비스. 이 테스트는 JWT 필터와 경로 허용만 보므로 Mock으로 둔다 (DB 없는 슬라이스 테스트)
    @MockitoBean
    private OAuthLoginService oauthLoginService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Test
    void requestWithoutTokenIsUnauthenticated() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/test/me")), "UNAUTHENTICATED", "로그인이 필요합니다.");
    }

    @Test
    void nonBearerAuthorizationIsUnauthenticated() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwdw==")),
                "UNAUTHENTICATED", "로그인이 필요합니다.");
    }

    @Test
    void expiredTokenIsTokenExpired() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, bearer(expiredToken()))),
                "TOKEN_EXPIRED", "로그인이 만료되었습니다.");
    }

    @Test
    void malformedTokenIsInvalidToken() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def.ghi")),
                "INVALID_TOKEN", "올바르지 않은 인증 정보입니다.");
    }

    @Test
    void validTokenPassesAndControllerReceivesUserId() throws Exception {
        mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, bearer(jwtProvider.createAccessToken(7L))))
                .andExpect(status().isOk())
                .andExpect(content().string("7"));
    }

    @Test
    void refreshIsPublicEvenWithExpiredAccessToken() throws Exception {
        mockMvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/refresh").header(HttpHeaders.AUTHORIZATION, bearer(expiredToken())))
                .andExpect(status().isOk());
    }

    @Test
    void devPathNeedsLoginOutsideLocalProfile() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/dev/ping")), "UNAUTHENTICATED", "로그인이 필요합니다.");
    }

    @Nested
    @ActiveProfiles("local")
    class LocalProfile {

        @Test
        void devPathIsPublic() throws Exception {
            mockMvc.perform(get("/dev/ping"))
                    .andExpect(status().isOk());
        }

        @Test
        void apiStillNeedsLogin() throws Exception {
            expectUnauthorized(mockMvc.perform(get("/api/test/me")), "UNAUTHENTICATED", "로그인이 필요합니다.");
        }
    }

    private void expectUnauthorized(ResultActions result, String code, String message) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details").isEmpty());
    }

    /** 31분 전에 발급된 토큰. 앱의 Clock(현재 시각) 기준으로 만료됐다. */
    private String expiredToken() {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofMinutes(31)), ClockConfig.SERVICE_ZONE);
        return new JwtProvider(jwtSecret, Duration.ofMinutes(30), past)
                .createAccessToken(7L);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @RestController
    static class TestController {

        @GetMapping("/api/test/me")
        Long me(@AuthenticationPrincipal Long userId) {
            return userId;
        }

        @PostMapping("/api/auth/refresh")
        String refresh() {
            return "ok";
        }

        @GetMapping("/dev/ping")
        String devPing() {
            return "pong";
        }
    }
}
