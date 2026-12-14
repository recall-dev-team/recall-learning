package com.recall.learning.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recall.learning.LearningIntegrationTest;
import com.recall.user.infrastructure.jwt.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** {@code GET /api/attempts/{id}}와 {@code POST /api/attempts/{id}/grade}를 확인합니다 (docs/API_SPEC.md "개인 학습"). */
class AttemptControllerTest extends LearningIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;

    @Test
    void getReturnsOwnAttemptBeforeAndAfterGrading() throws Exception {
        stubQuestion("기준 가");
        long attemptId = submitAndGetId(fixture.userId());

        fetch(fixture.userId(), attemptId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptId").value(attemptId))
                .andExpect(jsonPath("$.questionId").value(fixture.questionId()))
                .andExpect(jsonPath("$.answer").value("내 답"))
                .andExpect(jsonPath("$.confidence").value("UNSURE"))
                .andExpect(jsonPath("$.modelAnswer").value("모범 답안"))
                .andExpect(jsonPath("$.criterion").value("기준 가"))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.result").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.length()").value(8));

        grade(fixture.userId(), attemptId, "{\"result\":\"O\"}").andExpect(status().isOk());

        fetch(fixture.userId(), attemptId)
                .andExpect(jsonPath("$.status").value("GRADED"))
                .andExpect(jsonPath("$.result").value("O"));
    }

    @Test
    void gradeReturnsStepAndNextReviewDate() throws Exception {
        long attemptId = submitAndGetId(fixture.userId());

        grade(fixture.userId(), attemptId, "{\"result\":\"O\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptId").value(attemptId))
                .andExpect(jsonPath("$.result").value("O"))
                .andExpect(jsonPath("$.step").value(1))
                .andExpect(jsonPath("$.nextReviewDate").value("2026-12-16"))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void secondGradeIsAlreadyGraded() throws Exception {
        long attemptId = submitAndGetId(fixture.userId());
        grade(fixture.userId(), attemptId, "{\"result\":\"O\"}").andExpect(status().isOk());

        grade(fixture.userId(), attemptId, "{\"result\":\"X\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ALREADY_GRADED"))
                .andExpect(jsonPath("$.message").value("이미 채점한 풀이입니다."));
    }

    @Test
    void invalidGradeBodiesAreValidationErrors() throws Exception {
        long attemptId = submitAndGetId(fixture.userId());

        grade(fixture.userId(), attemptId, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("result"));
        grade(fixture.userId(), attemptId, "{\"result\":\"Z\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        grade(fixture.userId(), attemptId, "{\"result\":\"o\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        fetch(fixture.userId(), attemptId).andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @Test
    void anotherUsersAttemptIs404ForGetAndGradeAndStaysUngraded() throws Exception {
        long attemptId = submitAndGetId(fixture.userId());
        long other = newOtherUser();

        fetch(other, attemptId).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        grade(other, attemptId, "{\"result\":\"O\"}")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        fetch(fixture.userId(), attemptId).andExpect(jsonPath("$.status").value("SUBMITTED"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM review_state WHERE question_id = ?",
                Integer.class, fixture.questionId())).isZero();
    }

    @Test
    void unknownAttemptIs404() throws Exception {
        fetch(fixture.userId(), 999_999_999L).andExpect(status().isNotFound());
        grade(fixture.userId(), 999_999_999L, "{\"result\":\"O\"}").andExpect(status().isNotFound());
    }

    @Test
    void missingTokenIs401() throws Exception {
        mockMvc.perform(get("/api/attempts/1")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(post("/api/attempts/1/grade").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"O\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void attemptKeepsCriterionAfterQuestionCriterionChanges() throws Exception {
        stubQuestion("옛 기준");
        long oldId = submitAndGetId(fixture.userId());
        stubQuestion("새 기준");

        fetch(fixture.userId(), oldId).andExpect(jsonPath("$.criterion").value("옛 기준"));
        grade(fixture.userId(), oldId, "{\"result\":\"O\"}").andExpect(status().isOk());
        fetch(fixture.userId(), oldId).andExpect(jsonPath("$.criterion").value("옛 기준"));

        long newId = submitAndGetId(fixture.userId());
        fetch(fixture.userId(), newId).andExpect(jsonPath("$.criterion").value("새 기준"));
        fetch(fixture.userId(), oldId).andExpect(jsonPath("$.criterion").value("옛 기준"));
    }

    private long submitAndGetId(long userId) throws Exception {
        String json = mockMvc.perform(post("/api/learning/questions/" + fixture.questionId() + "/attempts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"내 답\",\"confidence\":\"UNSURE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.attemptId")).longValue();
    }

    private ResultActions fetch(long userId, long attemptId) throws Exception {
        return mockMvc.perform(get("/api/attempts/" + attemptId)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    private ResultActions grade(long userId, long attemptId, String json) throws Exception {
        return mockMvc.perform(post("/api/attempts/" + attemptId + "/grade")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String bearer(long userId) {
        return "Bearer " + jwtProvider.createAccessToken(userId);
    }
}
