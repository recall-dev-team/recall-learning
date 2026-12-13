package com.recall.learning.presentation;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recall.learning.LearningIntegrationTest;
import com.recall.meeting.application.dto.CurrentRangeInfo;
import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.user.infrastructure.jwt.JwtProvider;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * {@code GET /api/learning/today}의 JSON 모양과 오류 코드를 확인합니다 (docs/API_SPEC.md "GET /api/learning/today").
 * 기본 시각은 2026-12-13 10:00 KST.
 */
class TodayLearningControllerTest extends LearningIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;

    @Test
    void responseHasSpecShape() throws Exception {
        inStudy();
        when(openRangeReader.currentRange(fixture.studyId())).thenReturn(Optional.of(new CurrentRangeInfo(
                5L, "12/16 운영체제 모임", LocalDate.of(2026, 12, 16), List.of(fixture.questionId()))));
        when(questionReader.getQuestions(anyList())).thenReturn(List.of(new QuestionInfo(fixture.questionId(),
                fixture.studyId(), fixture.problemSetId(), "운영체제 4장", 23, "문제", "모범 답안", "O 기준")));

        today("").andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-13"))
                .andExpect(jsonPath("$.meeting.id").value(5))
                .andExpect(jsonPath("$.meeting.title").value("12/16 운영체제 모임"))
                .andExpect(jsonPath("$.meeting.meetingDate").value("2026-12-16"))
                .andExpect(jsonPath("$.meeting.daysLeft").value(3))
                .andExpect(jsonPath("$.newLearning.remaining").value(1))
                .andExpect(jsonPath("$.newLearning.recommendedToday").value(1))
                .andExpect(jsonPath("$.newLearning.doneToday").value(0))
                .andExpect(jsonPath("$.newLearning.items[0].questionId").value(fixture.questionId()))
                .andExpect(jsonPath("$.newLearning.items[0].problemSetTitle").value("운영체제 4장"))
                .andExpect(jsonPath("$.newLearning.items[0].order").value(23))
                .andExpect(jsonPath("$.carryOver.remaining").value(0))
                .andExpect(jsonPath("$.carryOver.items").isEmpty())
                .andExpect(jsonPath("$.review.dueCount").value(0))
                .andExpect(jsonPath("$.review.limit").value(50))
                .andExpect(jsonPath("$.review.items").isEmpty())
                .andExpect(jsonPath("$.unfinishedAttempts").isEmpty())
                .andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void noMeetingGivesNullFieldsThatAreStillPresent() throws Exception {
        inStudy();

        today("").andExpect(status().isOk())
                .andExpect(jsonPath("$.meeting").hasJsonPath())
                .andExpect(jsonPath("$.meeting").doesNotExist())
                .andExpect(jsonPath("$.newLearning").hasJsonPath())
                .andExpect(jsonPath("$.newLearning").doesNotExist());
    }

    @Test
    void recommendedTodayIsNullOnMeetingDay() throws Exception {
        inStudy();
        when(openRangeReader.currentRange(fixture.studyId())).thenReturn(Optional.of(new CurrentRangeInfo(
                5L, "모임", LocalDate.of(2026, 12, 13), List.of(fixture.questionId()))));

        today("").andExpect(status().isOk())
                .andExpect(jsonPath("$.meeting.daysLeft").value(0))
                .andExpect(jsonPath("$.newLearning.recommendedToday").hasJsonPath())
                .andExpect(jsonPath("$.newLearning.recommendedToday").doesNotExist());
    }

    @Test
    void limitsOutsideOneToHundredAreValidationErrors() throws Exception {
        inStudy();

        for (String query : List.of("?newLimit=0", "?newLimit=101", "?carryOverLimit=0", "?carryOverLimit=101",
                "?newLimit=abc")) {
            today(query).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        today("?newLimit=1&carryOverLimit=100").andExpect(status().isOk());
    }

    @Test
    void userWithoutStudyIs403() throws Exception {
        today("").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
    }

    @Test
    void missingTokenIs401() throws Exception {
        mockMvc.perform(get("/api/learning/today"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private void inStudy() {
        when(studyAccessReader.currentStudyId(fixture.userId())).thenReturn(Optional.of(fixture.studyId()));
    }

    private ResultActions today(String query) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/learning/today" + query)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(fixture.userId()));
        return mockMvc.perform(request);
    }
}
