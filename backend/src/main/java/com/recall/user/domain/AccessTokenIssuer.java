package com.recall.user.domain;

/**
 * Access Token을 발급합니다. 구현은 infrastructure의 {@code JwtProvider}입니다.
 *
 * <p>application은 infrastructure를 직접 부르지 않으므로(docs/CONVENTIONS.md "계층") domain에 이 인터페이스를 둡니다.
 */
public interface AccessTokenIssuer {

    String createAccessToken(Long userId);

    /** 응답의 {@code expiresIn}(초). */
    long accessTokenValiditySeconds();
}
