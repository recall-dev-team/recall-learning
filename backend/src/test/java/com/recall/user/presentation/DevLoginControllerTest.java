package com.recall.user.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recall.TestcontainersConfiguration;
import com.recall.user.application.DevUserSeeder;
import com.recall.user.domain.Provider;
import com.recall.user.domain.UserRepository;
import com.recall.user.infrastructure.jwt.JwtProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 개발용 로그인 {@code POST /dev/login}을 확인합니다 (docs/API_SPEC.md "POST /dev/login").
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DevLoginControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void devLoginIsUnauthenticatedOutsideLocalProfile() throws Exception {
        // 배포 환경처럼 local 프로필이 아니면 컨트롤러가 없고 /dev/**도 열리지 않는다 (docs/DOMAIN_RULES.md "회원")
        devLogin(mockMvc, "{\"userId\": 1}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private static ResultActions devLogin(MockMvc mockMvc, String body) throws Exception {
        return mockMvc.perform(post("/dev/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Nested
    @ActiveProfiles("local")
    class LocalProfile {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private DevUserSeeder devUserSeeder;

        @Autowired
        private JwtProvider jwtProvider;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Test
        void seedsFourDevUsersOnceEvenIfRunAgain() {
            devUserSeeder.run(null);

            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE provider = 'DEV'", Integer.class);
            assertThat(count).isEqualTo(4);
        }

        @Test
        void loginReturnsAccessTokenAndRefreshTokenCookie() throws Exception {
            Long userId = seedUserId(1);

            MvcResult result = devLogin(mockMvc, "{\"userId\": " + userId + "}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.expiresIn").value(1800))
                    .andReturn();

            String accessToken = JsonPath.read(result.getResponse().getContentAsString(),
                    "$.accessToken");
            assertThat(jwtProvider.parseUserId(accessToken)).isEqualTo(userId);

            String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
            assertThat(setCookie)
                    .startsWith("refresh_token=")
                    .contains("Path=/api/auth", "HttpOnly", "SameSite=Lax", "Max-Age=1209600")
                    // 테스트 요청은 HTTP라 Secure가 붙지 않는다
                    .doesNotContain("Secure");

            // DB에는 원문이 아니라 SHA-256 해시만 있다
            String refreshToken = setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));
            Integer stored = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM refresh_token WHERE user_id = ? AND token_hash = ?", Integer.class,
                    userId, sha256(refreshToken));
            Integer raw = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM refresh_token WHERE token_hash = ?", Integer.class, refreshToken);
            assertThat(stored).isEqualTo(1);
            assertThat(raw).isZero();
        }

        @Test
        void accessTokenFromDevLoginPassesAuthentication() throws Exception {
            MvcResult result = devLogin(mockMvc, "{\"userId\": " + seedUserId(1) + "}").andReturn();
            String accessToken = JsonPath.read(result.getResponse().getContentAsString(),
                    "$.accessToken");

            // 아직 /api 컨트롤러가 없으므로 401이 아니라 404가 나오면 인증을 통과한 것이다
            mockMvc.perform(get("/api/not-yet-implemented").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }

        @Test
        void expiredRefreshTokensOfUserAreDeletedOnLogin() throws Exception {
            Long userId = seedUserId(2);
            String expiredHash = "e".repeat(64);
            jdbcTemplate.update("""
                    INSERT INTO refresh_token (user_id, token_hash, expires_at, created_at, updated_at)
                    VALUES (?, ?, NOW() - INTERVAL 1 DAY, NOW(), NOW())
                    """, userId, expiredHash);

            devLogin(mockMvc, "{\"userId\": " + userId + "}").andExpect(status().isOk());

            Integer remaining = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM refresh_token WHERE token_hash = ?", Integer.class, expiredHash);
            assertThat(remaining).isZero();
        }

        @Test
        void unknownUserIsNotFound() throws Exception {
            devLogin(mockMvc, "{\"userId\": " + Long.MAX_VALUE + "}")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }

        @Test
        void missingUserIdIsValidationError() throws Exception {
            devLogin(mockMvc, "{}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }

        private Long seedUserId(int n) {
            return userRepository.findByProviderAndProviderId(Provider.DEV, "seed-" + n).orElseThrow().getId();
        }

        private static String sha256(String value) throws Exception {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        }
    }
}
