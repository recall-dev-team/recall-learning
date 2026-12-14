package com.recall.user.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 제공자 프로필에서 꺼낸 값. 제공자마다 다른 응답 모양은 infrastructure의 {@code OAuthAttributes}가 이 모양으로 바꿉니다
 * (docs/DOMAIN_RULES.md "회원"). 서비스 코드는 제공자를 몰라도 됩니다.
 *
 * <p>Spring Security의 인증 정보({@code OAuth2User})에는 이 값을 속성 Map으로 담아 넘깁니다. infrastructure(만드는 쪽)와
 * application(꺼내는 쪽, {@code OAuthLoginService})이 서로를 모르고 이 클래스만 알도록 Map 변환을 여기에 둡니다 (docs/CONVENTIONS.md "계층").
 *
 * @param email 제공자가 주지 않으면 {@code null}
 * @param name  닉네임 초기값. 없으면 {@code null}
 */
public record OAuthProfile(Provider provider, String providerId, String email, String name) {

    /** 인증 정보의 이름으로 쓰는 속성. 값이 반드시 있습니다. */
    public static final String PROVIDER_ID = "providerId";
    private static final String PROVIDER = "provider";
    private static final String EMAIL = "email";
    private static final String NAME = "name";

    public OAuthProfile {
        Objects.requireNonNull(provider);
        Objects.requireNonNull(providerId);
    }

    public Map<String, Object> toAttributes() {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put(PROVIDER, provider.name());
        attributes.put(PROVIDER_ID, providerId);
        if (email != null) {
            attributes.put(EMAIL, email);
        }
        if (name != null) {
            attributes.put(NAME, name);
        }
        return attributes;
    }

    public static OAuthProfile fromAttributes(Map<String, Object> attributes) {
        return new OAuthProfile(Provider.valueOf((String) attributes.get(PROVIDER)),
                (String) attributes.get(PROVIDER_ID), (String) attributes.get(EMAIL), (String) attributes.get(NAME));
    }
}
