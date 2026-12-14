package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import com.recall.global.error.BusinessException;
import com.recall.learning.LearningIntegrationTest;
import com.recall.learning.LearningTestClock;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.application.dto.TodayLearningResponse;
import com.recall.learning.application.dto.TodayLearningResponse.NewItem;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.domain.ReviewReason;
import com.recall.meeting.application.dto.CurrentRangeInfo;
import com.recall.meeting.application.dto.PreviousRangeQuestionInfo;
import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.study.domain.StudyErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 오늘의 학습 계산을 실제 MySQL과 고정 Clock으로 확인합니다 (docs/API_SPEC.md "개인 학습", docs/DOMAIN_RULES.md "개인 학습").
 * 기본 시각은 2026-12-13 10:00 KST이고, 모임 범위({@code OpenRangeReader})와 문제 정보({@code QuestionReader})는 가짜입니다.
 */
class TodayLearningServiceTest extends LearningIntegrationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final LocalDate MEETING_DATE = LocalDate.of(2026, 12, 16);

    @Autowired
    private TodayLearningService todayLearningService;
    @Autowired
    private AttemptService attemptService;

    /** 문제 id → 문제집 안 번호. 고정 문제({@code fixture.questionId()})는 1번. */
    private final Map<Long, Integer> orders = new HashMap<>();
    private final List<Long> extraQuestionIds = new ArrayList<>();

    @BeforeEach
    void setUpStudyAndQuestions() {
        orders.put(fixture.questionId(), 1);
        when(studyAccessReader.currentStudyId(fixture.userId())).thenReturn(Optional.of(fixture.studyId()));
        when(questionReader.getQuestions(anyList())).thenAnswer(inv -> {
            List<Long> ids = inv.getArgument(0);
            return ids.stream().filter(orders::containsKey).map(this::info).toList();
        });
    }

    @AfterEach
    void deleteExtraQuestions() {
        data.deleteLearningRows(extraQuestionIds);
        extraQuestionIds.forEach(data::deleteQuestion);
    }

    @Test
    void solvingRecommendedCountKeepsRecommendationAndEmptiesItems() {
        List<Long> range = questions(10);
        currentRange(range, MEETING_DATE);

        TodayLearningResponse before = today();
        // 10문제, 남은 일수 3 → 올림(10 ÷ 3) = 4
        assertThat(before.meeting().daysLeft()).isEqualTo(3);
        assertThat(before.newLearning().recommendedToday()).isEqualTo(4);
        assertThat(before.newLearning().doneToday()).isZero();
        assertThat(before.newLearning().remaining()).isEqualTo(10);
        assertThat(before.newLearning().items()).extracting(NewItem::questionId).containsExactlyElementsOf(range.subList(0, 4));

        range.subList(0, 4).forEach(this::submit);

        TodayLearningResponse after = today();
        assertThat(after.newLearning().recommendedToday()).isEqualTo(4);
        assertThat(after.newLearning().doneToday()).isEqualTo(4);
        assertThat(after.newLearning().remaining()).isEqualTo(6);
        assertThat(after.newLearning().items()).isEmpty();
    }

    @Test
    void nextDayRecalculatesFromNewStartRemainingAndDaysLeft() {
        List<Long> range = questions(10);
        currentRange(range, MEETING_DATE);
        range.subList(0, 4).forEach(this::submit);

        clock.set(kst(2026, 12, 14, 10, 0));
        TodayLearningResponse next = today();

        // 남은 6문제, 남은 일수 2 → 3
        assertThat(next.date()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(next.meeting().daysLeft()).isEqualTo(2);
        assertThat(next.newLearning().recommendedToday()).isEqualTo(3);
        assertThat(next.newLearning().doneToday()).isZero();
        assertThat(next.newLearning().items()).extracting(NewItem::questionId).containsExactlyElementsOf(range.subList(4, 7));
    }

    @Test
    void solvingMoreThanRecommendedDoesNotGoNegative() {
        List<Long> range = questions(6);
        currentRange(range, MEETING_DATE);
        range.subList(0, 3).forEach(this::submit); // 권장량 2보다 많이 풂

        TodayLearningResponse response = today();

        assertThat(response.newLearning().recommendedToday()).isEqualTo(2);
        assertThat(response.newLearning().doneToday()).isEqualTo(3);
        assertThat(response.newLearning().items()).isEmpty();
    }

    @Test
    void meetingDayHasNoRecommendationAndShowsUpToTwentyItems() {
        List<Long> range = questions(21);
        currentRange(range, TODAY);

        TodayLearningResponse response = today();

        assertThat(response.meeting().daysLeft()).isZero();
        assertThat(response.newLearning().recommendedToday()).isNull();
        assertThat(response.newLearning().remaining()).isEqualTo(21);
        assertThat(response.newLearning().items()).hasSize(TodayLearningService.DEFAULT_ITEM_COUNT);
    }

    @Test
    void noMeetingInProgressGivesNullMeetingAndNewLearning() {
        TodayLearningResponse response = today();

        assertThat(response.date()).isEqualTo(TODAY);
        assertThat(response.meeting()).isNull();
        assertThat(response.newLearning()).isNull();
        assertThat(response.carryOver().remaining()).isZero();
        assertThat(response.review().dueCount()).isZero();
        assertThat(response.unfinishedAttempts()).isEmpty();
    }

    @Test
    void newLimitOverridesRecommendation() {
        List<Long> range = questions(10);
        currentRange(range, MEETING_DATE);

        TodayLearningResponse response = todayLearningService.today(fixture.userId(), 7, null);

        assertThat(response.newLearning().recommendedToday()).isEqualTo(4);
        assertThat(response.newLearning().items()).extracting(NewItem::questionId).containsExactlyElementsOf(range.subList(0, 7));
    }

    @Test
    void midnightSplitsYesterdayAndTodayInSeoulTime() {
        List<Long> range = questions(4);
        currentRange(range, MEETING_DATE);
        // 2026-12-13 23:59:59 KST = 14:59:59 UTC (UTC 날짜로 계산하면 다음 날 것과 같은 날이 된다)
        clock.set(kst(2026, 12, 13, 23, 59, 59));
        submit(range.get(0));
        clock.set(kst(2026, 12, 14, 0, 0, 0));
        submit(range.get(1));

        TodayLearningResponse response = today();

        assertThat(response.date()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(response.newLearning().doneToday()).isEqualTo(1);
        // 오늘 아침 기준 남은 수 3, 남은 일수 2 → 2
        assertThat(response.newLearning().recommendedToday()).isEqualTo(2);
    }

    @Test
    void otherUsersAttemptsDoNotCount() {
        List<Long> range = questions(3);
        currentRange(range, MEETING_DATE);
        long other = newOtherUser();
        attemptService.submit(other, range.get(0), new SubmitAttemptRequest("답", Confidence.CONFIDENT));

        TodayLearningResponse response = today();

        assertThat(response.newLearning().remaining()).isEqualTo(3);
        assertThat(response.newLearning().doneToday()).isZero();
        assertThat(response.unfinishedAttempts()).isEmpty();
    }

    @Test
    void startedYesterdayButUngradedIsNeitherNewNorDoneTodayAndShowsAsUnfinished() {
        List<Long> range = questions(4);
        currentRange(range, MEETING_DATE);
        clock.set(kst(2026, 12, 12, 21, 0));
        long yesterday = submit(range.get(0)); // 어제 내고 아직 채점 안 함
        clock.reset();

        TodayLearningResponse response = today();

        // 오늘 아침 기준 남은 수 3, 남은 일수 3 → 1
        assertThat(response.newLearning().recommendedToday()).isEqualTo(1);
        assertThat(response.newLearning().doneToday()).isZero();
        assertThat(response.newLearning().remaining()).isEqualTo(3);
        assertThat(response.newLearning().items()).extracting(NewItem::questionId).containsExactly(range.get(1));
        assertThat(response.unfinishedAttempts()).extracting(u -> u.attemptId()).containsExactly(yesterday);
    }

    @Test
    void pastMeetingAndEmptyRangeGiveNoRecommendationWithoutError() {
        currentRange(List.of(), TODAY.minusDays(1));

        TodayLearningResponse response = today();

        assertThat(response.meeting().daysLeft()).isEqualTo(-1);
        assertThat(response.newLearning().recommendedToday()).isNull();
        assertThat(response.newLearning().remaining()).isZero();
        assertThat(response.newLearning().items()).isEmpty();
    }

    @Test
    void newLimitLargerThanUnsolvedGivesAllUnsolved() {
        List<Long> range = questions(3);
        currentRange(range, MEETING_DATE);
        submit(range.get(0));

        TodayLearningResponse response = todayLearningService.today(fixture.userId(), 100, null);

        assertThat(response.newLearning().items()).extracting(NewItem::questionId)
                .containsExactlyElementsOf(range.subList(1, 3));
    }

    @Test
    void otherUsersReviewStatesAndUngradedAttemptsAreNotMine() {
        List<Long> q = questions(2);
        long other = newOtherUser();
        insertReviewState(other, q.get(0), TODAY, true);
        attemptService.submit(other, q.get(1), new SubmitAttemptRequest("답", Confidence.UNSURE));
        insertReviewState(q.get(1), TODAY, false); // 내 복습. 남이 채점 전이어도 나에게서 빠지면 안 된다

        TodayLearningResponse response = today();

        assertThat(response.review().dueCount()).isEqualTo(1);
        assertThat(response.review().items()).extracting(i -> i.questionId()).containsExactly(q.get(1));
        assertThat(response.unfinishedAttempts()).isEmpty();
    }

    @Test
    void reviewOrdersConfidentWrongThenOldestDueThenIdAndSkipsUngraded() {
        List<Long> q = questions(6);
        insertReviewState(q.get(0), TODAY, false);                  // 오늘 예정
        insertReviewState(q.get(1), TODAY.minusDays(2), false);     // 지남
        insertReviewState(q.get(2), TODAY, true);                   // 확신 오답
        insertReviewState(q.get(3), TODAY.plusDays(1), false);      // 내일이라 아님
        insertReviewState(q.get(4), TODAY.minusDays(2), false);     // 지남, 같은 날이면 문제 id 순
        insertReviewState(q.get(5), TODAY, false);                  // 채점 전 풀이가 있어 빠짐
        submit(q.get(5));

        TodayLearningResponse response = today();

        assertThat(response.review().dueCount()).isEqualTo(4);
        assertThat(response.review().limit()).isEqualTo(TodayLearningService.REVIEW_LIMIT);
        assertThat(response.review().items()).extracting(i -> i.questionId(), i -> i.reason(), i -> i.dueDate())
                .containsExactly(
                        tuple(q.get(2), ReviewReason.CONFIDENT_WRONG, TODAY),
                        tuple(q.get(1), ReviewReason.OVERDUE, TODAY.minusDays(2)),
                        tuple(q.get(4), ReviewReason.OVERDUE, TODAY.minusDays(2)),
                        tuple(q.get(0), ReviewReason.DUE_TODAY, TODAY));
        assertThat(response.unfinishedAttempts()).extracting(u -> u.questionId()).containsExactly(q.get(5));
    }

    @Test
    void reviewShowsAtMostFiftyButCountsAll() {
        List<Long> q = questions(51);
        q.forEach(id -> insertReviewState(id, TODAY, false));

        TodayLearningResponse response = today();

        assertThat(response.review().dueCount()).isEqualTo(51);
        assertThat(response.review().items()).hasSize(50);
    }

    @Test
    void carryOverListsUnsolvedQuestionsOfPreviousRanges() {
        List<Long> q = questions(3);
        when(openRangeReader.previousRangeQuestions(fixture.studyId())).thenReturn(List.of(
                new PreviousRangeQuestionInfo(q.get(0), 3L, "12/9 운영체제 모임"),
                new PreviousRangeQuestionInfo(q.get(1), 3L, "12/9 운영체제 모임"),
                new PreviousRangeQuestionInfo(q.get(2), 3L, "12/9 운영체제 모임")));
        submit(q.get(1));

        TodayLearningResponse all = today();
        assertThat(all.carryOver().remaining()).isEqualTo(2);
        assertThat(all.carryOver().items()).extracting(i -> i.questionId(), i -> i.problemSetTitle(), i -> i.meetingTitle())
                .containsExactly(
                        tuple(q.get(0), "테스트 문제집", "12/9 운영체제 모임"),
                        tuple(q.get(2), "테스트 문제집", "12/9 운영체제 모임"));

        TodayLearningResponse limited = todayLearningService.today(fixture.userId(), null, 1);
        assertThat(limited.carryOver().remaining()).isEqualTo(2);
        assertThat(limited.carryOver().items()).hasSize(1);
    }

    @Test
    void unfinishedAttemptsAreUngradedOnesInSubmitOrder() {
        List<Long> q = questions(3);
        long a = submit(q.get(2));
        long b = submit(q.get(0));
        long graded = submit(q.get(1));
        attemptService.grade(fixture.userId(), graded, new GradeRequest(GradeResult.O));

        TodayLearningResponse response = today();

        assertThat(response.unfinishedAttempts()).extracting(u -> u.attemptId(), u -> u.questionId())
                .containsExactly(tuple(a, q.get(2)),
                        tuple(b, q.get(0)));
    }

    @Test
    void userWithoutStudyIsNotStudyMember() {
        long outsider = newOtherUser();

        assertThatThrownBy(() -> todayLearningService.today(outsider, null, null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(StudyErrorCode.NOT_STUDY_MEMBER));
    }

    private TodayLearningResponse today() {
        return todayLearningService.today(fixture.userId(), null, null);
    }

    /** 고정 문제를 첫째로, 같은 문제집에 문제를 더 만들어 모두 {@code count}개를 돌려줍니다. */
    private List<Long> questions(int count) {
        List<Long> ids = new ArrayList<>(List.of(fixture.questionId()));
        for (int order = 2; order <= count; order++) {
            long id = data.insertExtraQuestion(fixture, order);
            extraQuestionIds.add(id);
            orders.put(id, order);
            when(questionReader.getQuestion(id)).thenReturn(Optional.of(info(id)));
            ids.add(id);
        }
        return ids;
    }

    private void currentRange(List<Long> questionIds, LocalDate meetingDate) {
        when(openRangeReader.currentRange(fixture.studyId()))
                .thenReturn(Optional.of(new CurrentRangeInfo(5L, "12/16 운영체제 모임", meetingDate, questionIds)));
    }

    private long submit(Long questionId) {
        return attemptService.submit(fixture.userId(), questionId, new SubmitAttemptRequest("답", Confidence.UNSURE))
                .attemptId();
    }

    private void insertReviewState(Long questionId, LocalDate nextReviewDate, boolean lastConfidentWrong) {
        insertReviewState(fixture.userId(), questionId, nextReviewDate, lastConfidentWrong);
    }

    private void insertReviewState(long userId, Long questionId, LocalDate nextReviewDate, boolean lastConfidentWrong) {
        jdbcTemplate.update("""
                INSERT INTO review_state (user_id, question_id, step, next_review_date, last_confident_wrong,
                    version, created_at, updated_at)
                VALUES (?, ?, 1, ?, ?, 0, NOW(6), NOW(6))
                """, userId, questionId, nextReviewDate, lastConfidentWrong);
    }

    private QuestionInfo info(Long id) {
        return new QuestionInfo(id, fixture.studyId(), fixture.problemSetId(), "테스트 문제집", orders.get(id),
                "문제", "모범 답안", "O 기준");
    }

    private static Instant kst(int y, int mo, int d, int h, int mi) {
        return kst(y, mo, d, h, mi, 0);
    }

    private static Instant kst(int y, int mo, int d, int h, int mi, int s) {
        return ZonedDateTime.of(y, mo, d, h, mi, s, 0, LearningTestClock.ZONE).toInstant();
    }
}
