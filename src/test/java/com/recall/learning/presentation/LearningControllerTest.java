package com.recall.learning.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recall.global.error.BusinessException;
import com.recall.learning.LearningIntegrationTest;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.study.domain.StudyErrorCode;
import com.recall.user.infrastructure.jwt.JwtProvider;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * {@code POST /api/learning/questions/{questionId}/attempts}의 응답 모양과 오류 코드를 확인합니다
 * (docs/API_SPEC.md "POST /api/learning/questions/{questionId}/attempts").
 */
class LearningControllerTest extends LearningIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;

    @Test
    void submitReturns201WithAnswerAndCriterion() throws Exception {
        stubQuestion("실행 단위와 메모리 공유 여부의 차이를 모두 설명하면 O");

        submit(fixture.userId(), body("프로세스는 메모리를 따로 쓴다", "CONFIDENT"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attemptId").isNumber())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.isFirst").value(true))
                .andExpect(jsonPath("$.modelAnswer").value("모범 답안"))
                .andExpect(jsonPath("$.criterion").value("실행 단위와 메모리 공유 여부의 차이를 모두 설명하면 O"))
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void secondSubmitAfterGradingIsNotFirst() throws Exception {
        long attemptId = submitAndGetId();
        mockMvc.perform(post("/api/attempts/" + attemptId + "/grade")
                .header(HttpHeaders.AUTHORIZATION, bearer(fixture.userId()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"result\":\"X\"}"))
                .andExpect(status().isOk());

        submit(fixture.userId(), body("다시", "UNSURE"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isFirst").value(false))
                .andExpect(jsonPath("$.attemptId").value(org.hamcrest.Matchers.not((int) attemptId)));
    }

    @Test
    void answerOfMaxLengthIsAcceptedAndOneMoreIsRejected() throws Exception {
        assertThat(SubmitAttemptRequest.ANSWER_MAX_LENGTH).isEqualTo(1000);

        submit(fixture.userId(), body("가".repeat(1000), "CONFIDENT")).andExpect(status().isCreated());
        long other = newOtherUser();
        submit(other, body("가".repeat(1001), "CONFIDENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("answer"));
    }

    @Test
    void blankAnswerAndMissingConfidenceAreValidationErrors() throws Exception {
        submit(fixture.userId(), body("   ", "CONFIDENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("answer"));
        submit(fixture.userId(), "{\"answer\":\"답\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("confidence"));
        submit(fixture.userId(), "{\"confidence\":\"CONFIDENT\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void unknownConfidenceValueIsValidationError() throws Exception {
        submit(fixture.userId(), body("답", "SURE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void missingTokenIs401() throws Exception {
        mockMvc.perform(post("/api/learning/questions/" + fixture.questionId() + "/attempts")
                        .contentType(MediaType.APPLICATION_JSON).content(body("답", "CONFIDENT")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void unknownQuestionIs404() throws Exception {
        when(questionReader.getQuestion(999_999_001L)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/learning/questions/999999001/attempts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(fixture.userId()))
                        .contentType(MediaType.APPLICATION_JSON).content(body("답", "CONFIDENT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void nonMemberIs403AndOpenRangeIsNotChecked() throws Exception {
        doThrow(new BusinessException(StudyErrorCode.NOT_STUDY_MEMBER))
                .when(studyAccessReader).requireMember(fixture.userId(), fixture.studyId());

        submit(fixture.userId(), body("답", "CONFIDENT"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        verify(openRangeReader, never()).isOpen(anyLong(), anyLong());
    }

    @Test
    void questionOutsideOpenRangeIs403() throws Exception {
        when(openRangeReader.isOpen(fixture.studyId(), fixture.questionId())).thenReturn(false);

        submit(fixture.userId(), body("답", "CONFIDENT"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("QUESTION_NOT_OPEN"));
        assertThat(attemptCount()).isZero();
    }

    @Test
    void submitWhileUngradedAttemptExistsIsAttemptInProgressWithItsId() throws Exception {
        long firstId = submitAndGetId();

        submit(fixture.userId(), body("또", "CONFIDENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ATTEMPT_IN_PROGRESS"))
                .andExpect(jsonPath("$.message").value("채점하지 않은 풀이가 이미 있습니다."))
                .andExpect(jsonPath("$.details.length()").value(1))
                .andExpect(jsonPath("$.details[0].attemptId").value(firstId));
        assertThat(attemptCount()).isEqualTo(1);
    }

    @Test
    void getQuestionIsNewWithoutAnswerOrCriterion() throws Exception {
        getQuestion(fixture.userId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questionId").value(fixture.questionId()))
                .andExpect(jsonPath("$.question").value("문제"))
                .andExpect(jsonPath("$.type").value("NEW"))
                .andExpect(jsonPath("$.unfinishedAttemptId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$.modelAnswer").doesNotExist())
                .andExpect(jsonPath("$.criterion").doesNotExist());
    }

    @Test
    void getQuestionWithUngradedAttemptIsReviewWithItsId() throws Exception {
        long attemptId = submitAndGetId();

        getQuestion(fixture.userId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("REVIEW"))
                .andExpect(jsonPath("$.unfinishedAttemptId").value(attemptId))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void getQuestionAfterGradingIsReviewWithNullUnfinished() throws Exception {
        long attemptId = submitAndGetId();
        mockMvc.perform(post("/api/attempts/" + attemptId + "/grade")
                .header(HttpHeaders.AUTHORIZATION, bearer(fixture.userId()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"result\":\"O\"}"))
                .andExpect(status().isOk());

        getQuestion(fixture.userId())
                .andExpect(jsonPath("$.type").value("REVIEW"))
                .andExpect(jsonPath("$.unfinishedAttemptId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void getQuestionIgnoresAnotherUsersAttempts() throws Exception {
        submitAndGetId();
        long other = newOtherUser();

        getQuestion(other)
                .andExpect(jsonPath("$.type").value("NEW"))
                .andExpect(jsonPath("$.unfinishedAttemptId").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void getQuestionErrors() throws Exception {
        when(questionReader.getQuestion(999_999_002L)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/learning/questions/999999002")
                        .header(HttpHeaders.AUTHORIZATION, bearer(fixture.userId())))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));

        when(openRangeReader.isOpen(fixture.studyId(), fixture.questionId())).thenReturn(false);
        getQuestion(fixture.userId())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("QUESTION_NOT_OPEN"));

        doThrow(new BusinessException(StudyErrorCode.NOT_STUDY_MEMBER))
                .when(studyAccessReader).requireMember(fixture.userId(), fixture.studyId());
        getQuestion(fixture.userId())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));

        mockMvc.perform(get("/api/learning/questions/" + fixture.questionId()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private ResultActions getQuestion(long userId) throws Exception {
        return mockMvc.perform(get("/api/learning/questions/" + fixture.questionId())
                .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    private long submitAndGetId() throws Exception {
        String json = submit(fixture.userId(), body("답", "CONFIDENT")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(json, "$.attemptId")).longValue();
    }

    private ResultActions submit(long userId, String json) throws Exception {
        return mockMvc.perform(post("/api/learning/questions/" + fixture.questionId() + "/attempts")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String bearer(long userId) {
        return "Bearer " + jwtProvider.createAccessToken(userId);
    }

    private static String body(String answer, String confidence) {
        return "{\"answer\":\"" + answer + "\",\"confidence\":\"" + confidence + "\"}";
    }

    private int attemptCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attempt WHERE question_id = ?", Integer.class,
                fixture.questionId());
    }
}
