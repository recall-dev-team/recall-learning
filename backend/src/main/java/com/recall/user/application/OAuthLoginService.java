package com.recall.user.application;

import com.recall.user.application.dto.TokenIssueResult;
import com.recall.user.domain.OAuthProfile;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 소셜 로그인 성공 뒤의 처리: 사용자 찾기·만들기(=가입) → 토큰 발급 (docs/API_SPEC.md "인증"의 로그인 흐름).
 *
 * <p>이 클래스에는 트랜잭션이 없습니다. 같은 계정이 동시에 처음 로그인하면 {@link UserService#registerOAuthUser}의 트랜잭션이
 * 고유 제약 위반으로 롤백되는데, 그 위반을 트랜잭션이 끝난 여기서 잡고 같은 메서드를 다시 불러 새 트랜잭션에서 먼저 만들어진
 * 사용자를 찾습니다. 같은 트랜잭션 안에서 잡아 다시 조회하지 않습니다 (docs/API_SPEC.md "인증").
 */
@Service
public class OAuthLoginService {

    private final UserService userService;
    private final AuthService authService;

    public OAuthLoginService(UserService userService, AuthService authService) {
        this.userService = userService;
        this.authService = authService;
    }

    /**
     * 인증 정보의 속성({@code OAuth2User.getAttributes()})으로 로그인합니다. 속성은 {@code CustomOAuth2UserService}가
     * {@link OAuthProfile#toAttributes()}로 만든 것이고, presentation이 domain을 직접 부르지 않도록 변환을 여기서 합니다.
     */
    public TokenIssueResult login(Map<String, Object> attributes) {
        return login(OAuthProfile.fromAttributes(attributes));
    }

    public TokenIssueResult login(OAuthProfile profile) {
        Long userId;
        try {
            userId = userService.registerOAuthUser(profile);
        } catch (DataIntegrityViolationException e) {
            userId = userService.registerOAuthUser(profile);
        }
        return authService.oauthLogin(userId);
    }
}
