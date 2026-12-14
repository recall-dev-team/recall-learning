package com.recall.user.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recall.TestcontainersConfiguration;
import com.recall.user.application.AuthService;
import com.recall.user.application.dto.TokenIssueResult;
import com.recall.user.domain.Provider;
import com.recall.user.domain.User;
import com.recall.user.domain.UserRepository;
import com.recall.user.infrastructure.jwt.JwtProvider;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Access Token 재발급 {@code POST /api/auth/refresh}와 로그아웃 {@code POST /api/auth/logout}을 확인합니다
 * (docs/API_SPEC.md "POST /api/auth/refresh", "POST /api/auth/logout").
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Clock clock;

    @Test
    void refreshReturnsNewAccessTokenThatPassesAuthentication() throws Exception {
        Long userId = newUserId();
        TokenIssueResult tokens = authService.devLogin(userId);

        MvcResult result = refresh(tokens.refreshToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(1800))
                // 회전하지 않으므로(P1) 새 Refresh Token 쿠키를 주지 않는다
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andReturn();

        String accessToken = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        assertThat(jwtProvider.parseUserId(accessToken)).isEqualTo(userId);
        // 받은 토큰으로 로그인이 필요한 API(로그아웃)를 부를 수 있다
        logout(accessToken, tokens.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void refreshWithoutCookieIsInvalidRefreshToken() throws Exception {
        expectInvalidRefreshToken(mockMvc.perform(post("/api/auth/refresh")));
    }

    @Test
    void refreshWithUnknownTokenIsInvalidRefreshToken() throws Exception {
        expectInvalidRefreshToken(refresh("not-issued-token"));
    }

    @Test
    void refreshWithExpiredTokenIsInvalidRefreshToken() throws Exception {
        Long userId = newUserId();
        TokenIssueResult tokens = authService.devLogin(userId);
        jdbcTemplate.update("UPDATE refresh_token SET expires_at = ? WHERE user_id = ?",
                LocalDateTime.now(clock).minusMinutes(1), userId);

        expectInvalidRefreshToken(refresh(tokens.refreshToken()));
    }

    @Test
    void logoutDeletesRefreshTokenAndExpiresCookie() throws Exception {
        Long userId = newUserId();
        TokenIssueResult tokens = authService.devLogin(userId);

        String setCookie = logout(tokens.accessToken(), tokens.refreshToken())
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertThat(setCookie)
                .startsWith("refresh_token=;")
                .contains("Path=/api/auth", "Max-Age=0", "HttpOnly", "SameSite=Lax");
        assertThat(tokenCount(userId)).isZero();
    }

    @Test
    void refreshAfterLogoutIsInvalidRefreshToken() throws Exception {
        // 로그아웃한 Refresh Token으로는 다시 받을 수 없다
        TokenIssueResult tokens = authService.devLogin(newUserId());
        logout(tokens.accessToken(), tokens.refreshToken()).andExpect(status().isOk());

        expectInvalidRefreshToken(refresh(tokens.refreshToken()));
    }

    @Test
    void logoutNeedsLogin() throws Exception {
        TokenIssueResult tokens = authService.devLogin(newUserId());

        mockMvc.perform(post("/api/auth/logout").cookie(refreshCookie(tokens.refreshToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void logoutWithoutCookieStillSucceedsAndExpiresCookie() throws Exception {
        TokenIssueResult tokens = authService.devLogin(newUserId());

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
    }

    @Test
    void logoutDoesNotDeleteAnotherUsersToken() throws Exception {
        TokenIssueResult mine = authService.devLogin(newUserId());
        Long otherUserId = newUserId();
        TokenIssueResult others = authService.devLogin(otherUserId);

        logout(mine.accessToken(), others.refreshToken()).andExpect(status().isOk());

        assertThat(tokenCount(otherUserId)).isEqualTo(1);
        refresh(others.refreshToken()).andExpect(status().isOk());
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh").cookie(refreshCookie(refreshToken)));
    }

    private ResultActions logout(String accessToken, String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .cookie(refreshCookie(refreshToken)));
    }

    private static Cookie refreshCookie(String value) {
        return new Cookie("refresh_token", value);
    }

    private static void expectInvalidRefreshToken(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"))
                .andExpect(jsonPath("$.message").value("다시 로그인해 주세요."));
    }

    private Integer tokenCount(Long userId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM refresh_token WHERE user_id = ?", Integer.class,
                userId);
    }

    /** 테스트끼리 토큰이 섞이지 않도록 매번 새 사용자를 만든다. */
    private Long newUserId() {
        String providerId = "auth-test-" + UUID.randomUUID();
        return userRepository.save(User.create(Provider.DEV, providerId, null, "테스터", LocalDateTime.now(clock)))
                .getId();
    }
}
