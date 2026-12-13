package com.recall.user.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recall.TestcontainersConfiguration;
import com.recall.user.domain.OAuthProfile;
import com.recall.user.domain.Provider;
import com.recall.user.domain.User;
import com.recall.user.domain.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Google 로그인 흐름 중 제공자를 부르지 않고 확인할 수 있는 부분입니다 (docs/API_SPEC.md "인증"): 제공자로 보내기, 실패 처리,
 * 성공 처리(쿠키 → refresh). 실제 Google과 주고받는 부분(코드 교환, 프로필 조회)은 수동으로 확인합니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GoogleOAuthLoginTest {

    /** OAuth 진행 상태 쿠키 (infrastructure의 HttpCookieOAuth2AuthorizationRequestRepository). */
    private static final String STATE_COOKIE = "oauth2_auth_request";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private OAuth2SuccessHandler successHandler;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private Clock clock;

    @Test
    void authorizationRedirectsToGoogleWithStateInCookieNotSession() throws Exception {
        MvcResult result = mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().isFound())
                .andReturn();

        var location = UriComponentsBuilder.fromUriString(result.getResponse().getHeader(HttpHeaders.LOCATION))
                .build();
        assertThat(location.getHost()).isEqualTo("accounts.google.com");
        assertThat(location.getQueryParams().getFirst("client_id")).isEqualTo("test-google-client-id");
        assertThat(location.getQueryParams().getFirst("redirect_uri"))
                .isEqualTo("http://localhost/login/oauth2/code/google");
        assertThat(location.getQueryParams().getFirst("scope")).isEqualTo("profile%20email");
        assertThat(location.getQueryParams().getFirst("state")).isNotBlank();

        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).startsWith("oauth2_auth_request=");
        assertThat(result.getRequest().getSession(false)).as("STATELESS: 세션을 만들지 않는다").isNull();
    }

    @Test
    void redirectUriFollowsForwardedHostOfViteProxy() throws Exception {
        // Vite proxy(5173)·Nginx 뒤에서도 브라우저가 보는 주소로 돌아오게 한다 (server.forward-headers-strategy=framework)
        MvcResult result = mockMvc.perform(get("/oauth2/authorization/google")
                        .header("X-Forwarded-Host", "localhost:5173")
                        .header("X-Forwarded-Proto", "http"))
                .andExpect(status().isFound())
                .andReturn();

        String redirectUri = UriComponentsBuilder.fromUriString(result.getResponse().getHeader(HttpHeaders.LOCATION))
                .build().getQueryParams().getFirst("redirect_uri");
        assertThat(redirectUri).isEqualTo("http://localhost:5173/login/oauth2/code/google");
    }

    @Test
    void callbackWithoutStateCookieGoesToLoginError() throws Exception {
        mockMvc.perform(get("/login/oauth2/code/google").param("code", "abc").param("state", "unknown"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void callbackWithWrongStateGoesToLoginError() throws Exception {
        MvcResult start = mockMvc.perform(get("/oauth2/authorization/google")).andReturn();
        Cookie stateCookie = start.getResponse().getCookie(STATE_COOKIE);

        mockMvc.perform(get("/login/oauth2/code/google").param("code", "abc").param("state", "forged")
                        .cookie(stateCookie))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login?error"))
                // 진행 쿠키는 Spring이 돌아온 요청을 처리하면서 지운다 (실패 처리기가 따로 지우지 않음)
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.startsWith(STATE_COOKIE + "=;"),
                                org.hamcrest.Matchers.containsString("Max-Age=0"))));
    }

    @Test
    void userCancelledAtGoogleGoesToLoginError() throws Exception {
        MvcResult start = mockMvc.perform(get("/oauth2/authorization/google")).andReturn();
        Cookie stateCookie = start.getResponse().getCookie(STATE_COOKIE);
        String state = UriComponentsBuilder.fromUriString(start.getResponse().getHeader(HttpHeaders.LOCATION))
                .build().getQueryParams().getFirst("state");

        mockMvc.perform(get("/login/oauth2/code/google").param("error", "access_denied").param("state", state)
                        .cookie(stateCookie))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.startsWith(STATE_COOKIE + "=;")));
    }

    @Test
    void successSetsRefreshCookieAndRedirectsWithoutTokenInUrl() throws Exception {
        User user = userRepository.save(User.create(Provider.GOOGLE, "success-" + UUID.randomUUID(), null, "지우",
                LocalDateTime.now(clock).minusDays(1)));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        // CustomOAuth2UserService가 만드는 인증 정보와 같은 모양: 이미 가입한 사용자의 프로필
        var principal = new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("ROLE_USER")),
                new OAuthProfile(Provider.GOOGLE, user.getProviderId(), "jiwoo@example.com", "바뀐 이름").toAttributes(),
                OAuthProfile.PROVIDER_ID);
        successHandler.onAuthenticationSuccess(request, response, new TestingAuthenticationToken(principal, null));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login/success");
        String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).startsWith("refresh_token=").contains("HttpOnly", "Path=/api/auth", "SameSite=Lax");

        // /login/success 화면이 이 쿠키로 Access Token을 받는다
        String refreshToken = setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));
        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", refreshToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
        User after = userRepository.findById(user.getId()).orElseThrow();
        assertThat(after.getLastLoginAt()).isAfter(LocalDateTime.now(clock).minusMinutes(1));
        assertThat(after.getNickname()).isEqualTo("지우");
        assertThat(after.getEmail()).isEqualTo("jiwoo@example.com");
    }
}
