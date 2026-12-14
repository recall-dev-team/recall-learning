package com.recall.user.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.recall.TestcontainersConfiguration;
import com.recall.user.domain.OAuthProfile;
import com.recall.user.domain.Provider;
import com.recall.user.domain.User;
import com.recall.user.domain.UserRepository;
import com.recall.user.infrastructure.jwt.JwtProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 소셜 로그인 사용자 찾기·만들기와 토큰 발급을 실제 DB로 확인합니다 (docs/DOMAIN_RULES.md "회원", docs/API_SPEC.md "인증"). 트랜잭션 경계와 동시 첫
 * 로그인을 보려고 테스트 트랜잭션 없이 실행하고 끝나면 지웁니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class OAuthLoginServiceTest {

    @Autowired
    private OAuthLoginService service;
    @Autowired
    private AuthService authService;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<String> providerIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (String providerId : providerIds) {
            jdbcTemplate.update("DELETE r FROM refresh_token r JOIN users u ON r.user_id = u.id "
                    + "WHERE u.provider = 'GOOGLE' AND u.provider_id = ?", providerId);
            jdbcTemplate.update("DELETE FROM users WHERE provider = 'GOOGLE' AND provider_id = ?", providerId);
        }
    }

    @Test
    void firstLoginCreatesUserWithProfile() {
        String sub = newSub();

        long id = login(sub, "jiwoo@example.com", "지우");

        User user = userRepository.findById(id).orElseThrow();
        assertThat(user.getProvider()).isEqualTo(Provider.GOOGLE);
        assertThat(user.getProviderId()).isEqualTo(sub);
        assertThat(user.getEmail()).isEqualTo("jiwoo@example.com");
        assertThat(user.getNickname()).isEqualTo("지우");
    }

    @Test
    void secondLoginKeepsNicknameAndUpdatesEmail() {
        String sub = newSub();
        long id = login(sub, "old@example.com", "지우");

        long again = login(sub, "new@example.com", "바뀐 구글 이름");

        assertThat(again).isEqualTo(id);
        assertThat(countUsers(sub)).isEqualTo(1);
        User user = userRepository.findById(id).orElseThrow();
        assertThat(user.getNickname()).isEqualTo("지우");
        assertThat(user.getEmail()).isEqualTo("new@example.com");
    }

    @Test
    void loginWithPrincipalAttributesFindsSameUser() {
        // 성공 처리기는 인증 정보의 속성을 그대로 넘긴다 (CustomOAuth2UserService가 OAuthProfile.toAttributes()로 만든 것)
        String sub = newSub();
        long id = login(sub, null, "지우");

        var tokens = service.login(new OAuthProfile(Provider.GOOGLE, sub, "jiwoo@example.com", "다른 이름").toAttributes());

        assertThat(jwtProvider.parseUserId(tokens.accessToken())).isEqualTo(id);
        assertThat(userRepository.findById(id).orElseThrow().getEmail()).isEqualTo("jiwoo@example.com");
    }

    @Test
    void missingNameGetsTemporaryNickname() {
        long id = login(newSub(), null, null);

        assertThat(userRepository.findById(id).orElseThrow().getNickname()).matches("사용자\\d{4}");
    }

    @Test
    void concurrentFirstLoginCreatesOneUser() throws Exception {
        String sub = newSub();
        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Long>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(executor.submit(() -> {
                start.await();
                return login(sub, "same@example.com", "동시");
            }));
        }
        start.countDown();
        List<Long> ids = new ArrayList<>();
        for (Future<Long> result : results) {
            ids.add(result.get()); // 고유 제약 위반이 밖으로 새면 여기서 예외
        }
        executor.shutdown();

        assertThat(ids).containsOnly(ids.getFirst());
        assertThat(countUsers(sub)).isEqualTo(1);
    }

    @Test
    void concurrentFirstLoginOfDifferentUsersDoesNotDeadlock() throws Exception {
        // 새 사용자끼리 만료 토큰 삭제의 갭 락 구간이 겹치던 데드락 (AuthService의 로그인 트랜잭션은 READ COMMITTED).
        // 고치기 전에는 4명 × 20번에서 80번 중 52번 실패했다
        int rounds = 20;
        int threads = 4;
        for (int round = 0; round < rounds; round++) {
            ExecutorService executor = Executors.newFixedThreadPool(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Long>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                String sub = newSub();
                results.add(executor.submit(() -> {
                    start.await();
                    return login(sub, null, "동시");
                }));
            }
            start.countDown();
            for (Future<Long> result : results) {
                result.get(); // 데드락이면 CannotAcquireLockException
            }
            executor.shutdown();
        }
    }

    @Test
    void concurrentLoginOfSameUserDoesNotDeadlock() throws Exception {
        // 외래 키 공유 락 → users 갱신 순서로 엇갈리던 데드락 (AuthService가 사용자 행을 먼저 잠가 순서대로 실행)
        String sub = newSub();
        long id = login(sub, null, "지우");
        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Long>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(executor.submit(() -> {
                start.await();
                return login(sub, null, "지우");
            }));
        }
        start.countDown();
        for (Future<Long> result : results) {
            assertThat(result.get()).isEqualTo(id);
        }
        executor.shutdown();

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM refresh_token WHERE user_id = ?", Integer.class, id))
                .isEqualTo(1 + threads);
    }

    /** 로그인하고, 발급된 토큰의 사용자 id를 돌려줍니다. Refresh Token도 실제로 쓸 수 있는지 함께 확인합니다. */
    private long login(String sub, String email, String name) {
        var tokens = service.login(new OAuthProfile(Provider.GOOGLE, sub, email, name));
        long userId = jwtProvider.parseUserId(tokens.accessToken());
        assertThat(jwtProvider.parseUserId(authService.refresh(tokens.refreshToken()).accessToken())).isEqualTo(userId);
        return userId;
    }

    private String newSub() {
        String sub = "oauth-test-" + UUID.randomUUID();
        providerIds.add(sub);
        return sub;
    }

    private int countUsers(String sub) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE provider = 'GOOGLE' AND provider_id = ?",
                Integer.class, sub);
    }
}
