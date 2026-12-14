package com.recall.user.infrastructure.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.user.domain.OAuthProfile;
import com.recall.user.domain.Provider;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;

class CustomOAuth2UserServiceTest {

    @Test
    void googleResponseBecomesOAuthProfileAttributes() {
        OAuth2User principal = CustomOAuth2UserService.toPrincipal("google",
                Map.of("sub", "1234567890", "email", "jiwoo@example.com", "name", "지우", "picture", "https://x"));

        assertThat(principal.getName()).isEqualTo("1234567890");
        assertThat(OAuthProfile.fromAttributes(principal.getAttributes()))
                .isEqualTo(new OAuthProfile(Provider.GOOGLE, "1234567890", "jiwoo@example.com", "지우"));
        assertThat(principal.getAttributes()).doesNotContainKey("picture");
    }

    @Test
    void missingEmailAndNameStayNull() {
        OAuth2User principal = CustomOAuth2UserService.toPrincipal("google", Map.of("sub", "1"));

        assertThat(OAuthProfile.fromAttributes(principal.getAttributes()))
                .isEqualTo(new OAuthProfile(Provider.GOOGLE, "1", null, null));
    }
}
