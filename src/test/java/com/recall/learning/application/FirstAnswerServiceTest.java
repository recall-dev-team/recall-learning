package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.learning.LearningIntegrationTest;
import com.recall.learning.application.dto.FirstAnswersResponse;
import com.recall.learning.application.dto.FirstAnswersResponse.Answer;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.domain.LearningErrorCode;
import com.recall.study.domain.StudyErrorCode;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 첫 답변 비교의 대상과 권한을 실제 MySQL로 확인합니다 (docs/DOMAIN_RULES.md). */
class FirstAnswerServiceTest extends LearningIntegrationTest {

    @Autowired
    private FirstAnswerService firstAnswerService;
    @Autowired
    private AttemptService attemptService;

    @Test
    void showsOnlyGradedFirstAnswersOfActiveMembersAndMarksMine() {
        long other = newOtherUser();
        long ungraded = newOtherUser();
        long left = newOtherUser();
        solve(fixture.userId(), "내 첫 답", Confidence.CONFIDENT, GradeResult.O);
        solve(fixture.userId(), "내 두 번째 답", Confidence.CONFIDENT, GradeResult.O);
        solve(other, "다른 사람 답", Confidence.UNSURE, GradeResult.X);
        attemptService.submit(ungraded, fixture.questionId(), new SubmitAttemptRequest("채점 전 답", Confidence.UNSURE));
        solve(left, "탈퇴한 사람 답", Confidence.CONFIDENT, GradeResult.O);
        when(studyAccessReader.activeMemberIds(fixture.studyId())).thenReturn(List.of(fixture.userId(), other, ungraded));

        FirstAnswersResponse response = firstAnswerService.firstAnswers(fixture.userId(), fixture.questionId());

        assertThat(response.questionId()).isEqualTo(fixture.questionId());
        assertThat(response.answers())
                .extracting(Answer::answer, Answer::confidence, Answer::result, Answer::mine)
                .containsExactlyInAnyOrder(
                        tuple("내 첫 답", Confidence.CONFIDENT, GradeResult.O, true),
                        tuple("다른 사람 답", Confidence.UNSURE, GradeResult.X, false));
    }

    @Test
    void criterionAtThatTimeIsSnapshotAndCurrentCriterionIsLatest() {
        long other = newOtherUser();
        stubQuestion("예전 기준");
        solve(other, "예전에 낸 답", Confidence.CONFIDENT, GradeResult.O);
        stubQuestion("바뀐 기준");
        solve(fixture.userId(), "나중에 낸 답", Confidence.CONFIDENT, GradeResult.O);
        when(studyAccessReader.activeMemberIds(fixture.studyId())).thenReturn(List.of(fixture.userId(), other));

        FirstAnswersResponse response = firstAnswerService.firstAnswers(fixture.userId(), fixture.questionId());

        assertThat(response.currentCriterion()).isEqualTo("바뀐 기준");
        assertThat(response.answers())
                .extracting(Answer::answer, Answer::criterionAtThatTime)
                .containsExactlyInAnyOrder(tuple("예전에 낸 답", "예전 기준"), tuple("나중에 낸 답", "바뀐 기준"));
    }

    @Test
    void cannotSeeBeforeGradingOwnFirstAttempt() {
        long other = newOtherUser();
        solve(other, "다른 사람 답", Confidence.CONFIDENT, GradeResult.O);
        when(studyAccessReader.activeMemberIds(fixture.studyId())).thenReturn(List.of(fixture.userId(), other));

        assertErrorCode(LearningErrorCode.OWN_GRADING_REQUIRED.name());

        attemptService.submit(fixture.userId(), fixture.questionId(), new SubmitAttemptRequest("답", Confidence.UNSURE));
        assertErrorCode(LearningErrorCode.OWN_GRADING_REQUIRED.name());
    }

    @Test
    void accessErrors() {
        when(questionReader.getQuestion(999_999_003L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> firstAnswerService.firstAnswers(fixture.userId(), 999_999_003L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GlobalErrorCode.NOT_FOUND));

        when(openRangeReader.isOpen(fixture.studyId(), fixture.questionId())).thenReturn(false);
        assertErrorCode(LearningErrorCode.QUESTION_NOT_OPEN.name());

        doThrow(new BusinessException(StudyErrorCode.NOT_STUDY_MEMBER))
                .when(studyAccessReader).requireMember(fixture.userId(), fixture.studyId());
        assertErrorCode(StudyErrorCode.NOT_STUDY_MEMBER.name());
    }

    private void assertErrorCode(String code) {
        assertThatThrownBy(() -> firstAnswerService.firstAnswers(fixture.userId(), fixture.questionId()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(((Enum<?>) e.getErrorCode()).name()).isEqualTo(code));
    }

    private void solve(long userId, String answer, Confidence confidence, GradeResult result) {
        long attemptId = attemptService.submit(userId, fixture.questionId(), new SubmitAttemptRequest(answer, confidence))
                .attemptId();
        attemptService.grade(userId, attemptId, new GradeRequest(result));
    }
}
