package com.recall.user.infrastructure.oauth;

import com.recall.user.domain.OAuthProfile;
import com.recall.user.domain.Provider;
import java.util.Map;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/**
 * 제공자별 프로필 응답을 {@link OAuthProfile}로 바꿉니다 (docs/DOMAIN_RULES.md "회원"). 서비스 코드는 제공자를 몰라도 됩니다.
 *
 * <p>P0는 Google만 있습니다. Naver·Kakao(P1)는 여기에 변환만 더합니다.
 */
final class OAuthAttributes {

    private OAuthAttributes() {
    }

    static OAuthProfile of(String registrationId, Map<String, Object> attributes) {
        if ("google".equals(registrationId)) {
            return new OAuthProfile(Provider.GOOGLE, required(attributes, "sub"), text(attributes, "email"),
                    text(attributes, "name"));
        }
        throw new OAuth2AuthenticationException(new OAuth2Error("unsupported_provider"),
                "지원하지 않는 로그인 제공자입니다: " + registrationId);
    }

    private static String required(Map<String, Object> attributes, String key) {
        String value = text(attributes, key);
        if (value == null || value.isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_user_info"),
                    "제공자 응답에 사용자 번호(" + key + ")가 없습니다.");
        }
        return value;
    }

    private static String text(Map<String, Object> attributes, String key) {
        Object value = attributes.get(key);
        return value == null ? null : value.toString();
    }
}
