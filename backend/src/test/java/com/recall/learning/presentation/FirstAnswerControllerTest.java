package com.recall.learning.presentation;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recall.learning.LearningIntegrationTest;
import com.recall.learning.application.AttemptService;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.user.infrastructure.jwt.JwtProvider;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** {@code GET /api/learning/questions/{questionId}/first-answers}의 응답 모양과 오류 코드를 확인합니다 (docs/API_SPEC.md). */
class FirstAnswerControllerTest extends LearningIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private AttemptService attemptService;

    @Test
    void answersHaveNoNameUserIdOrSubmittedTime() throws Exception {
        long other = newOtherUser();
        solve(fixture.userId(), "내 답");
        solve(other, "다른 사람 답");
        when(studyAccessReader.activeMemberIds(fixture.studyId())).thenReturn(List.of(fixture.userId(), other));

        firstAnswers(fixture.userId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$.questionId").value(fixture.questionId()))
                .andExpect(jsonPath("$.currentCriterion").value("O 기준"))
                .andExpect(jsonPath("$.answers.length()").value(2))
                .andExpect(jsonPath("$.answers[0].length()").value(5))
                .andExpect(jsonPath("$.answers[1].length()").value(5))
                .andExpect(jsonPath("$.answers[?(@.mine == true)].answer").value("내 답"))
                .andExpect(jsonPath("$.answers[?(@.mine == false)].answer").value("다른 사람 답"))
                .andExpect(jsonPath("$.answers[0].criterionAtThatTime").value("O 기준"));
    }

    @Test
    void beforeOwnGradingIs403() throws Exception {
        when(studyAccessReader.activeMemberIds(fixture.studyId())).thenReturn(List.of(fixture.userId()));

        firstAnswers(fixture.userId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWN_GRADING_REQUIRED"));
    }

    @Test
    void missingTokenIs401() throws Exception {
        mockMvc.perform(get(path()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private ResultActions firstAnswers(long userId) throws Exception {
        return mockMvc.perform(get(path()).header(HttpHeaders.AUTHORIZATION,
                "Bearer " + jwtProvider.createAccessToken(userId)));
    }

    private String path() {
        return "/api/learning/questions/" + fixture.questionId() + "/first-answers";
    }

    private void solve(long userId, String answer) {
        long attemptId = attemptService.submit(userId, fixture.questionId(),
                new SubmitAttemptRequest(answer, Confidence.CONFIDENT)).attemptId();
        attemptService.grade(userId, attemptId, new GradeRequest(GradeResult.O));
    }
}
