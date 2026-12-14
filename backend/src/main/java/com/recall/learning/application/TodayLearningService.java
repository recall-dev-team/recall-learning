package com.recall.learning.application;

import com.recall.global.error.BusinessException;
import com.recall.learning.application.dto.TodayLearningResponse;
import com.recall.learning.application.dto.TodayLearningResponse.CarryOver;
import com.recall.learning.application.dto.TodayLearningResponse.CarryOverItem;
import com.recall.learning.application.dto.TodayLearningResponse.Meeting;
import com.recall.learning.application.dto.TodayLearningResponse.NewItem;
import com.recall.learning.application.dto.TodayLearningResponse.NewLearning;
import com.recall.learning.application.dto.TodayLearningResponse.Review;
import com.recall.learning.application.dto.TodayLearningResponse.ReviewItem;
import com.recall.learning.application.dto.TodayLearningResponse.UnfinishedAttempt;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.DailyQuotaCalculator;
import com.recall.learning.domain.FirstAttemptStart;
import com.recall.learning.domain.ReviewReason;
import com.recall.learning.domain.ReviewStateRepository;
import com.recall.meeting.application.OpenRangeReader;
import com.recall.meeting.application.dto.CurrentRangeInfo;
import com.recall.meeting.application.dto.PreviousRangeQuestionInfo;
import com.recall.problemset.application.QuestionReader;
import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.study.application.StudyAccessReader;
import com.recall.study.domain.StudyErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 오늘의 학습 (docs/API_SPEC.md "개인 학습", docs/DOMAIN_RULES.md "개인 학습").
 * 자정 일괄 갱신 없이 요청할 때마다 한국 시간 기준으로 계산합니다.
 *
 * <p>"풀었다"는 첫 답안을 냈다는 뜻입니다. 채점 전 풀이도 푼 것으로 보며, 그런 문제는 {@code unfinishedAttempts}로만 나옵니다.
 *
 * <p>문제 하나는 한 모임의 범위에만 들어가므로({@code meeting_question (question_id)} 고유 제약, docs/ERD.md "고유 제약")
 * 같은 문제가 {@code newLearning}과 {@code carryOver}에 함께 나오지 않습니다.
 */
@Service
public class TodayLearningService {

    /** 권장량이 없을 때(남은 일수 0 이하)의 새 학습 개수와 이월 문제의 기본 개수. */
    static final int DEFAULT_ITEM_COUNT = 20;
    static final int REVIEW_LIMIT = 50;

    private final AttemptRepository attemptRepository;
    private final ReviewStateRepository reviewStateRepository;
    private final StudyAccessReader studyAccessReader;
    private final OpenRangeReader openRangeReader;
    private final QuestionReader questionReader;
    private final Clock clock;

    public TodayLearningService(AttemptRepository attemptRepository, ReviewStateRepository reviewStateRepository,
            StudyAccessReader studyAccessReader, OpenRangeReader openRangeReader, QuestionReader questionReader,
            Clock clock) {
        this.attemptRepository = attemptRepository;
        this.reviewStateRepository = reviewStateRepository;
        this.studyAccessReader = studyAccessReader;
        this.openRangeReader = openRangeReader;
        this.questionReader = questionReader;
        this.clock = clock;
    }

    /**
     * @param newLimit 주면 권장량 계산 대신 아직 안 푼 문제 중 앞에서 이 개수만큼. null이면 계산대로
     * @param carryOverLimit 이월 문제 개수. null이면 {@value #DEFAULT_ITEM_COUNT}
     * @throws BusinessException 속한 스터디가 없으면 403 {@code NOT_STUDY_MEMBER}
     */
    @Transactional(readOnly = true)
    public TodayLearningResponse today(Long userId, Integer newLimit, Integer carryOverLimit) {
        Long studyId = studyAccessReader.currentStudyId(userId)
                .orElseThrow(() -> new BusinessException(StudyErrorCode.NOT_STUDY_MEMBER));
        LocalDate today = LocalDate.now(clock);

        CurrentRangeInfo range = openRangeReader.currentRange(studyId).orElse(null);
        Meeting meeting = null;
        NewLearning newLearning = null;
        if (range != null) {
            long daysLeft = DailyQuotaCalculator.daysLeft(today, range.meetingDate());
            meeting = new Meeting(range.meetingId(), range.meetingTitle(), range.meetingDate(), daysLeft);
            newLearning = newLearning(userId, range.questionIds(), today, daysLeft, newLimit);
        }
        int carryOverCount = carryOverLimit == null ? DEFAULT_ITEM_COUNT : carryOverLimit;
        return new TodayLearningResponse(today, meeting, newLearning,
                carryOver(userId, studyId, carryOverCount), review(userId, today), unfinishedAttempts(userId));
    }

    /**
     * 권장량은 오늘 아침 기준 남은 수로 나눠 하루 동안 바뀌지 않게 합니다. 지금 남은 수로 나누면 권장량만큼 풀고 다시 열 때마다
     * 새 권장량이 나와 오늘 할 일이 끝나지 않습니다.
     */
    private NewLearning newLearning(Long userId, List<Long> rangeQuestionIds, LocalDate today, long daysLeft,
            Integer newLimit) {
        List<Long> rangeIds = rangeQuestionIds.stream().distinct().toList();
        Map<Long, LocalDateTime> startedAt = firstAttemptStarts(userId, rangeIds);
        LocalDateTime startOfToday = today.atStartOfDay();
        int startedBeforeToday = (int) startedAt.values().stream().filter(t -> t.isBefore(startOfToday)).count();
        int doneToday = startedAt.size() - startedBeforeToday;
        int startRemaining = rangeIds.size() - startedBeforeToday;
        Integer recommendedToday = DailyQuotaCalculator.recommendedToday(startRemaining, daysLeft);

        int itemCount;
        if (newLimit != null) {
            itemCount = newLimit;
        } else if (recommendedToday != null) {
            itemCount = Math.max(recommendedToday - doneToday, 0);
        } else {
            itemCount = DEFAULT_ITEM_COUNT;
        }
        List<Long> unsolved = rangeIds.stream().filter(id -> !startedAt.containsKey(id)).toList();
        List<NewItem> items = questionReader.getQuestions(unsolved.stream().limit(itemCount).toList()).stream()
                .map(q -> new NewItem(q.questionId(), q.problemSetTitle(), q.orderNo()))
                .toList();
        return new NewLearning(unsolved.size(), recommendedToday, doneToday, items);
    }

    /** 이전 범위에서 한 번도 풀지 않은 문제. 권장량 계산에는 넣지 않습니다. */
    private CarryOver carryOver(Long userId, Long studyId, int limit) {
        Map<Long, PreviousRangeQuestionInfo> previous = new LinkedHashMap<>();
        openRangeReader.previousRangeQuestions(studyId).forEach(p -> previous.putIfAbsent(p.questionId(), p));
        Map<Long, LocalDateTime> started = firstAttemptStarts(userId, previous.keySet());
        List<PreviousRangeQuestionInfo> unsolved = previous.values().stream()
                .filter(p -> !started.containsKey(p.questionId()))
                .toList();

        List<PreviousRangeQuestionInfo> picked = unsolved.stream().limit(limit).toList();
        Map<Long, QuestionInfo> questions = questionReader.getQuestions(
                        picked.stream().map(PreviousRangeQuestionInfo::questionId).toList()).stream()
                .collect(Collectors.toMap(QuestionInfo::questionId, Function.identity()));
        List<CarryOverItem> items = new ArrayList<>();
        for (PreviousRangeQuestionInfo p : picked) {
            QuestionInfo q = questions.get(p.questionId());
            if (q != null) {
                items.add(new CarryOverItem(p.questionId(), q.problemSetTitle(), p.meetingTitle()));
            }
        }
        return new CarryOver(unsolved.size(), items);
    }

    private Review review(Long userId, LocalDate today) {
        List<ReviewItem> items = reviewStateRepository.findDue(userId, today, REVIEW_LIMIT).stream()
                .map(s -> new ReviewItem(s.getQuestionId(), ReviewReason.of(s, today), s.getNextReviewDate()))
                .toList();
        return new Review(reviewStateRepository.countDue(userId, today), REVIEW_LIMIT, items);
    }

    private List<UnfinishedAttempt> unfinishedAttempts(Long userId) {
        return attemptRepository.findOpenAttemptSummaries(userId).stream()
                .map(a -> new UnfinishedAttempt(a.attemptId(), a.questionId()))
                .toList();
    }

    /** questionId → 첫 답안 시각. 빈 목록으로 IN 조회를 하지 않습니다. */
    private Map<Long, LocalDateTime> firstAttemptStarts(Long userId, Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        return attemptRepository.findFirstAttemptStarts(userId, questionIds).stream()
                .collect(Collectors.toMap(FirstAttemptStart::questionId, FirstAttemptStart::startedAt));
    }
}
