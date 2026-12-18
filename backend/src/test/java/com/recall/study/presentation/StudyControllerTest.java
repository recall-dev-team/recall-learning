package com.recall.study.presentation;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recall.TestcontainersConfiguration;
import com.recall.study.domain.StudyMemberRepository;
import com.recall.study.domain.StudyRepository;
import com.recall.study.infrastructure.StudyTestData;
import com.recall.user.infrastructure.jwt.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 스터디 API의 상태 코드와 JSON 모양을 확인합니다 (docs/API_SPEC.md "스터디"). 테스트마다 롤백됩니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StudyControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private StudyRepository studyRepository;
    @Autowired
    private StudyMemberRepository studyMemberRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private StudyTestData data;

    @BeforeEach
    void setUp() {
        data = new StudyTestData(jdbcTemplate, studyRepository, studyMemberRepository);
    }

    @Test
    void createReturns201WithLeaderRoleAndInviteCode() throws Exception {
        long userId = data.insertUser();

        create(userId, "CS 면접 스터디")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("CS 면접 스터디"))
                .andExpect(jsonPath("$.inviteCode").isString())
                .andExpect(jsonPath("$.role").value("LEADER"));
    }

    @Test
    void createRejectsBlankAndTooLongName() throws Exception {
        long userId = data.insertUser();

        create(userId, " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        create(userId, "가".repeat(51)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void createTwiceReturnsAlreadyInStudy() throws Exception {
        long userId = data.insertUser();
        create(userId, "첫 스터디").andExpect(status().isCreated());

        create(userId, "둘째 스터디")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ALREADY_IN_STUDY"));
    }

    @Test
    void studyApisNeedLogin() throws Exception {
        mockMvc.perform(post("/api/studies").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"스터디\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/studies/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void joinReturnsDetailWithNullInviteCodeForMember() throws Exception {
        long leader = data.insertUser("하은");
        long member = data.insertUser("지우");
        String inviteCode = createAndReadInviteCode(leader);

        join(member, inviteCode.toLowerCase())
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"inviteCode\":null")))
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[0].nickname").value("하은"))
                .andExpect(jsonPath("$.members[0].role").value("LEADER"))
                .andExpect(jsonPath("$.members[1].nickname").value("지우"))
                .andExpect(jsonPath("$.members[1].role").value("MEMBER"));
    }

    @Test
    void joinWithUnknownCodeReturns404() throws Exception {
        join(data.insertUser(), "ZZZZZZ")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVALID_INVITE_CODE"));
    }

    /** 한도를 넘은 6번째 요청은 가입 처리 전에 막혀 404 대신 429를 받습니다. 다른 계정은 영향을 받지 않습니다. */
    @Test
    void sixthJoinWithinMinuteReturns429WithRetryAfter() throws Exception {
        long userId = data.insertUser();
        for (int i = 0; i < 5; i++) {
            join(userId, "ZZZZZZ").andExpect(status().isNotFound());
        }

        join(userId, "ZZZZZZ")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("[1-9][0-9]*")))
                .andExpect(jsonPath("$.code").value("JOIN_RATE_LIMITED"));

        join(data.insertUser(), "ZZZZZZ").andExpect(status().isNotFound());
    }

    @Test
    void detailShowsInviteCodeToLeaderAndRejectsOthersWith403() throws Exception {
        long leader = data.insertUser();
        String body = create(leader, "스터디").andReturn().getResponse().getContentAsString();
        Number studyId = JsonPath.read(body, "$.id");
        String inviteCode = JsonPath.read(body, "$.inviteCode");

        detail(leader, studyId.longValue())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inviteCode").value(inviteCode));

        long outsider = data.insertUser();
        detail(outsider, studyId.longValue())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        detail(outsider, Long.MAX_VALUE)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
    }

    private String createAndReadInviteCode(long userId) throws Exception {
        String body = create(userId, "CS 면접 스터디").andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.inviteCode");
    }

    private ResultActions create(long userId, String name) throws Exception {
        return mockMvc.perform(post("/api/studies")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\"}"));
    }

    private ResultActions join(long userId, String inviteCode) throws Exception {
        return mockMvc.perform(post("/api/studies/join")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"inviteCode\":\"" + inviteCode + "\"}"));
    }

    private ResultActions detail(long userId, long studyId) throws Exception {
        return mockMvc.perform(get("/api/studies/" + studyId).header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    private String bearer(long userId) {
        return "Bearer " + jwtProvider.createAccessToken(userId);
    }
}
