package com.recall.user.infrastructure.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.user.domain.OAuthProfile;
import com.recall.user.domain.Provider;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

class OAuthAttributesTest {

    @Test
    void googleUsesSubEmailAndName() {
        OAuthProfile profile = OAuthAttributes.of("google",
                Map.of("sub", "1234567890", "email", "jiwoo@example.com", "name", "지우", "picture", "https://x"));

        assertThat(profile).isEqualTo(new OAuthProfile(Provider.GOOGLE, "1234567890", "jiwoo@example.com", "지우"));
    }

    @Test
    void emailAndNameMayBeMissing() {
        assertThat(OAuthAttributes.of("google", Map.of("sub", "1")))
                .isEqualTo(new OAuthProfile(Provider.GOOGLE, "1", null, null));
    }

    @Test
    void missingSubIsAuthenticationFailure() {
        assertThatThrownBy(() -> OAuthAttributes.of("google", Map.of("email", "a@example.com")))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(e -> ((OAuth2AuthenticationException) e).getError().getErrorCode())
                .isEqualTo("invalid_user_info");
    }

    @Test
    void unknownProviderIsAuthenticationFailure() {
        // Naver·Kakao는 P1. 설정이 없으면 여기까지 오지 않지만, 변환이 없는 제공자는 실패로 끝낸다
        assertThatThrownBy(() -> OAuthAttributes.of("naver", Map.of("response", Map.of("id", "1"))))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .extracting(e -> ((OAuth2AuthenticationException) e).getError().getErrorCode())
                .isEqualTo("unsupported_provider");
    }
}
