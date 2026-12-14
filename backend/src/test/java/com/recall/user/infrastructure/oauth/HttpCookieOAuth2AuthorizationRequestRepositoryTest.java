package com.recall.user.infrastructure.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import tools.jackson.databind.json.JsonMapper;

class HttpCookieOAuth2AuthorizationRequestRepositoryTest {

    private final HttpCookieOAuth2AuthorizationRequestRepository repository =
            new HttpCookieOAuth2AuthorizationRequestRepository(JsonMapper.builder().build());

    private final OAuth2AuthorizationRequest original = OAuth2AuthorizationRequest.authorizationCode()
            .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
            .clientId("client-id")
            .redirectUri("http://localhost:5173/login/oauth2/code/google")
            .scopes(Set.of("profile", "email"))
            .state("state-123")
            .attributes(Map.of("registration_id", "google"))
            .authorizationRequestUri("https://accounts.google.com/o/oauth2/v2/auth?state=state-123")
            .build();

    @Test
    void savedRequestIsLoadedBackFromCookie() {
        MockHttpServletResponse saveResponse = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(original, new MockHttpServletRequest(), saveResponse);

        String setCookie = saveResponse.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).startsWith("oauth2_auth_request=").contains("HttpOnly", "SameSite=Lax", "Path=/",
                "Max-Age=180");

        OAuth2AuthorizationRequest loaded = repository.loadAuthorizationRequest(requestWith(cookieValue(setCookie)));
        assertThat(loaded).isNotNull();
        assertThat(loaded.getState()).isEqualTo("state-123");
        assertThat(loaded.getClientId()).isEqualTo("client-id");
        assertThat(loaded.getRedirectUri()).isEqualTo(original.getRedirectUri());
        assertThat(loaded.getAuthorizationUri()).isEqualTo(original.getAuthorizationUri());
        assertThat(loaded.getScopes()).containsExactlyInAnyOrder("profile", "email");
        assertThat(loaded.getAttributes()).containsEntry("registration_id", "google");
        assertThat(loaded.getAuthorizationRequestUri()).isEqualTo(original.getAuthorizationRequestUri());
    }

    @Test
    void removeReturnsRequestAndExpiresCookie() {
        MockHttpServletResponse saveResponse = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(original, new MockHttpServletRequest(), saveResponse);
        MockHttpServletResponse removeResponse = new MockHttpServletResponse();

        OAuth2AuthorizationRequest removed = repository.removeAuthorizationRequest(
                requestWith(cookieValue(saveResponse.getHeader(HttpHeaders.SET_COOKIE))), removeResponse);

        assertThat(removed.getState()).isEqualTo("state-123");
        assertThat(removeResponse.getHeader(HttpHeaders.SET_COOKIE)).startsWith("oauth2_auth_request=;")
                .contains("Max-Age=0");
    }

    @Test
    void missingOrBrokenCookieMeansNoRequest() {
        assertThat(repository.loadAuthorizationRequest(new MockHttpServletRequest())).isNull();
        assertThat(repository.loadAuthorizationRequest(requestWith("not-base64-$$"))).isNull();
        assertThat(repository.loadAuthorizationRequest(requestWith("eyJmb28iOiJiYXIifQ"))).isNull(); // {"foo":"bar"}
    }

    private static MockHttpServletRequest requestWith(String value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(HttpCookieOAuth2AuthorizationRequestRepository.COOKIE_NAME, value));
        return request;
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }
}
