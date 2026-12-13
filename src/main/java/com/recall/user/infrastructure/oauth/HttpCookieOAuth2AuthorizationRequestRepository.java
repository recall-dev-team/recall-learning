package com.recall.user.infrastructure.oauth;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * OAuth 진행 중 상태(로그인 요청 정보와 {@code state})를 세션 대신 쿠키에 저장합니다 (docs/API_SPEC.md "인증").
 *
 * <p>Spring Security는 제공자로 보낼 때 만든 요청 정보를 돌아올 때 꺼내 {@code state}를 비교합니다. 기본 구현은 세션에
 * 저장하지만 이 서버는 세션을 쓰지 않으므로(STATELESS) 쿠키에 둡니다.
 *
 * <p>쿠키는 사용자가 바꿀 수 있는 값이라 Java 직렬화(역직렬화 공격 위험) 대신 필요한 필드만 JSON으로 저장하고, 읽지 못하면 없는
 * 것으로 봅니다. 그러면 Spring이 로그인 실패로 처리합니다.
 */
@Component
public class HttpCookieOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    static final String COOKIE_NAME = "oauth2_auth_request";
    /** 제공자 로그인·동의를 마치고 돌아오기까지 기다리는 시간. */
    static final Duration MAX_AGE = Duration.ofMinutes(3);

    private final JsonMapper jsonMapper;

    public HttpCookieOAuth2AuthorizationRequestRepository(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return decode(cookie.getValue());
            }
        }
        return null;
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest, HttpServletRequest request,
                                         HttpServletResponse response) {
        if (authorizationRequest == null) {
            deleteCookie(request, response);
            return;
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(request, encode(authorizationRequest), MAX_AGE).toString());
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
                                                                 HttpServletResponse response) {
        OAuth2AuthorizationRequest authorizationRequest = loadAuthorizationRequest(request);
        deleteCookie(request, response);
        return authorizationRequest;
    }

    void deleteCookie(HttpServletRequest request, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(request, "", Duration.ZERO).toString());
    }

    /**
     * 제공자에서 돌아오는 요청은 다른 사이트에서 시작한 최상위 이동(GET)이라 {@code SameSite=Lax}면 쿠키가 붙습니다. 로그인 전에만
     * 쓰는 값이라 {@code Path=/}로 둡니다.
     */
    private static ResponseCookie cookie(HttpServletRequest request, String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(request.isSecure())
                .path("/")
                .sameSite("Lax")
                .maxAge(maxAge)
                .build();
    }

    private String encode(OAuth2AuthorizationRequest r) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("authorizationUri", r.getAuthorizationUri());
        fields.put("clientId", r.getClientId());
        fields.put("redirectUri", r.getRedirectUri());
        fields.put("scopes", r.getScopes());
        fields.put("state", r.getState());
        fields.put("additionalParameters", r.getAdditionalParameters());
        fields.put("attributes", r.getAttributes());
        fields.put("authorizationRequestUri", r.getAuthorizationRequestUri());
        byte[] json = jsonMapper.writeValueAsBytes(fields);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json);
    }

    @SuppressWarnings("unchecked")
    private OAuth2AuthorizationRequest decode(String value) {
        try {
            byte[] json = Base64.getUrlDecoder().decode(value);
            Map<String, Object> fields = jsonMapper.readValue(json, Map.class);
            Set<String> scopes = new LinkedHashSet<>((java.util.Collection<String>) fields.get("scopes"));
            return OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri((String) fields.get("authorizationUri"))
                    .clientId((String) fields.get("clientId"))
                    .redirectUri((String) fields.get("redirectUri"))
                    .scopes(scopes)
                    .state((String) fields.get("state"))
                    .additionalParameters((Map<String, Object>) fields.get("additionalParameters"))
                    .attributes((Map<String, Object>) fields.get("attributes"))
                    .authorizationRequestUri((String) fields.get("authorizationRequestUri"))
                    .build();
        } catch (IllegalArgumentException | ClassCastException | NullPointerException | JacksonException e) {
            // 바뀌었거나 깨진 쿠키: 없는 것으로 보면 Spring이 authorization_request_not_found로 실패 처리한다
            return null;
        }
    }
}
