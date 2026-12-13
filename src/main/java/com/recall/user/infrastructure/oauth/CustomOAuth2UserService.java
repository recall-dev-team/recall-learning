package com.recall.user.infrastructure.oauth;

import com.recall.user.domain.OAuthProfile;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

/**
 * 제공자에서 프로필을 받아 제공자와 상관없는 {@link OAuthProfile} 모양으로 바꿉니다 (docs/API_SPEC.md "인증"의 로그인 흐름).
 *
 * <p>외부 연동만 하고 사용자 저장은 하지 않습니다. 사용자 찾기·만들기와 토큰 발급은 성공 처리({@code OAuth2SuccessHandler})가
 * application의 {@code OAuthLoginService}로 합니다. infrastructure는 같은 도메인의 domain만 부르기 때문입니다
 * (docs/CONVENTIONS.md "계층").
 */
@Component
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User providerUser = super.loadUser(userRequest);
        return toPrincipal(userRequest.getClientRegistration().getRegistrationId(), providerUser.getAttributes());
    }

    /** 제공자 응답을 인증 정보로 바꿉니다. 제공자 호출(위)과 나눠 두어 테스트에서 응답만 넣어 부를 수 있습니다. */
    static OAuth2User toPrincipal(String registrationId, Map<String, Object> attributes) {
        OAuthProfile profile = OAuthAttributes.of(registrationId, attributes);
        return new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("ROLE_USER")), profile.toAttributes(),
                OAuthProfile.PROVIDER_ID);
    }
}
