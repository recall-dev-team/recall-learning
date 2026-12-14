package com.recall.user.infrastructure.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recall.global.error.BusinessException;
import com.recall.user.domain.UserErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/**
 * Access Token의 내용(sub·iat·exp만, HS256)과 만료·위조 판정을 확인합니다 (docs/API_SPEC.md §0.2).
 */
class JwtProviderTest {

    private static final String SECRET = "test-only-jwt-secret-not-for-production-use-0123456789";
    private static final String OTHER_SECRET = "another-test-only-secret-for-signature-check-987654321";
    private static final Duration VALIDITY = Duration.ofMinutes(30);
    private static final Instant ISSUED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final JwtProvider provider = providerAt(ISSUED_AT, SECRET);

    @Test
    void createdTokenReturnsUserId() {
        String token = provider.createAccessToken(7L);

        assertThat(provider.parseUserId(token)).isEqualTo(7L);
    }

    @Test
    void tokenHasOnlySubIatExpSignedWithHs256() {
        String token = provider.createAccessToken(7L);

        Jws<Claims> jws = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .clock(() -> java.util.Date.from(ISSUED_AT))
                .build()
                .parseSignedClaims(token);

        assertThat(jws.getHeader().getAlgorithm()).isEqualTo("HS256");
        assertThat(jws.getPayload().keySet()).containsExactlyInAnyOrder("sub", "iat", "exp");
        assertThat(jws.getPayload().getSubject()).isEqualTo("7");
        assertThat(jws.getPayload().getIssuedAt().toInstant()).isEqualTo(ISSUED_AT);
        assertThat(jws.getPayload().getExpiration().toInstant()).isEqualTo(ISSUED_AT.plus(VALIDITY));
        assertThat(provider.accessTokenValiditySeconds()).isEqualTo(1800);
    }

    @Test
    void tokenIsValidJustBeforeExpiry() {
        String token = provider.createAccessToken(7L);

        JwtProvider later = providerAt(ISSUED_AT.plus(VALIDITY).minusSeconds(1), SECRET);

        assertThat(later.parseUserId(token)).isEqualTo(7L);
    }

    @Test
    void expiredTokenIsTokenExpired() {
        String token = provider.createAccessToken(7L);

        JwtProvider afterExpiry = providerAt(ISSUED_AT.plus(VALIDITY).plusSeconds(1), SECRET);

        assertThatThrownBy(() -> afterExpiry.parseUserId(token))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.TOKEN_EXPIRED));
    }

    @Test
    void tokenSignedWithOtherKeyIsInvalid() {
        String token = providerAt(ISSUED_AT, OTHER_SECRET).createAccessToken(7L);

        assertInvalid(token);
    }

    @Test
    void malformedTokenIsInvalid() {
        assertInvalid("not-a-jwt");
        assertInvalid("");
    }

    @Test
    void unsignedTokenIsInvalid() {
        String unsigned = Jwts.builder().subject("7").expiration(java.util.Date.from(ISSUED_AT.plusSeconds(60))).compact();

        assertInvalid(unsigned);
    }

    @Test
    void secretShorterThan32BytesIsRejected() {
        assertThatThrownBy(() -> providerAt(ISSUED_AT, "too-short-secret"))
                .isInstanceOf(WeakKeyException.class);
    }

    private void assertInvalid(String token) {
        assertThatThrownBy(() -> provider.parseUserId(token))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.INVALID_TOKEN));
    }

    private static JwtProvider providerAt(Instant now, String secret) {
        return new JwtProvider(secret, VALIDITY, Clock.fixed(now, ZoneId.of("Asia/Seoul")));
    }
}
