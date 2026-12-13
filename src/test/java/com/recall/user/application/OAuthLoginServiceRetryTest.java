package com.recall.user.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.recall.user.application.dto.TokenIssueResult;
import com.recall.user.domain.OAuthProfile;
import com.recall.user.domain.Provider;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** 동시 첫 로그인의 고유 제약 위반 뒤 다시 부르는 경로를 정해진 순서로 확인합니다. 실제 DB 동시성은 OAuthLoginServiceTest. */
class OAuthLoginServiceRetryTest {

    @Test
    void uniqueViolationIsRetriedOnceThenTokensAreIssued() {
        UserService userService = mock(UserService.class);
        AuthService authService = mock(AuthService.class);
        when(userService.registerOAuthUser(any()))
                .thenThrow(new DataIntegrityViolationException("uk_users_provider"))
                .thenReturn(7L);
        TokenIssueResult tokens = new TokenIssueResult("access", 1800, "refresh", Duration.ofDays(14));
        when(authService.oauthLogin(7L)).thenReturn(tokens);

        TokenIssueResult result = new OAuthLoginService(userService, authService)
                .login(new OAuthProfile(Provider.GOOGLE, "1", null, "지우"));

        assertThat(result).isSameAs(tokens);
        verify(userService, times(2)).registerOAuthUser(any());
    }
}
