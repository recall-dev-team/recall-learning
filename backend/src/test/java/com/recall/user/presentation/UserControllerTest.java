package com.recall.user.presentation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recall.TestcontainersConfiguration;
import com.recall.user.domain.Provider;
import com.recall.user.domain.User;
import com.recall.user.domain.UserRepository;
import com.recall.user.infrastructure.jwt.JwtProvider;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 정보 조회 {@code GET /api/users/me}를 확인합니다 (docs/API_SPEC.md §2, §9).
 *
 * <p>소속 스터디는 study의 실제 계약({@code StudyAccessReader})으로 채우므로 스터디·구성원 행을 DB에 직접 넣습니다.
 * 테스트마다 롤백됩니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private Clock clock;

    @Test
    void meWithoutStudyHasNullStudy() throws Exception {
        User user = newUser(Provider.GOOGLE, "지우");

        me(user.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId()))
                .andExpect(jsonPath("$.nickname").value("지우"))
                .andExpect(jsonPath("$.provider").value("google"))
                .andExpect(jsonPath("$.study").doesNotExist())
                .andExpect(jsonPath("$.study").hasJsonPath());
    }

    @Test
    void meWithStudyHasStudyAndRole() throws Exception {
        User user = newUser(Provider.DEV, "개발용");
        long studyId = insertStudy("CS 면접 스터디");
        insertMember(studyId, user.getId(), "MEMBER", "ACTIVE");

        me(user.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("dev"))
                .andExpect(jsonPath("$.study.id").value(studyId))
                .andExpect(jsonPath("$.study.name").value("CS 면접 스터디"))
                .andExpect(jsonPath("$.study.role").value("MEMBER"));
    }

    @Test
    void leftStudyIsNotCurrentStudy() throws Exception {
        User user = newUser(Provider.GOOGLE, "떠난사람");
        insertMember(insertStudy("떠난 스터디"), user.getId(), "LEADER", "LEFT");

        me(user.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.study").doesNotExist());
    }

    @Test
    void meWithoutTokenIsUnauthenticated() throws Exception {
        // API_SPEC §9 "토큰 없이 API 요청"
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void meWithInvalidTokenIsInvalidToken() throws Exception {
        // API_SPEC §9 "서명이 틀린 토큰"
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void meOfDeletedUserIsNotFound() throws Exception {
        me(Long.MAX_VALUE)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private ResultActions me(Long userId) throws Exception {
        return mockMvc.perform(get("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(userId)));
    }

    private User newUser(Provider provider, String nickname) {
        return userRepository.save(User.create(provider, "me-test-" + UUID.randomUUID(), null, nickname,
                LocalDateTime.now(clock)));
    }

    private long insertStudy(String name) {
        String inviteCode = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        jdbcTemplate.update("INSERT INTO study (name, invite_code, created_at, updated_at) VALUES (?, ?, NOW(6), NOW(6))",
                name, inviteCode);
        return jdbcTemplate.queryForObject("SELECT id FROM study WHERE invite_code = ?", Long.class, inviteCode);
    }

    private void insertMember(long studyId, long userId, String role, String status) {
        jdbcTemplate.update("""
                INSERT INTO study_member (study_id, user_id, role, status, active_flag, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, NOW(6), NOW(6))
                """, studyId, userId, role, status, "ACTIVE".equals(status) ? 1 : null);
    }
}
