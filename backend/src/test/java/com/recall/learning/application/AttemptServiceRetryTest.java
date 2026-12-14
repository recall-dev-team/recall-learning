package com.recall.learning.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.recall.global.error.BusinessException;
import com.recall.learning.application.dto.GradeRequest;
import com.recall.learning.application.dto.SubmitAttemptRequest;
import com.recall.learning.domain.Attempt;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.Confidence;
import com.recall.learning.domain.GradeResult;
import com.recall.learning.domain.ReviewState;
import com.recall.learning.domain.ReviewStateRepository;
import com.recall.meeting.application.OpenRangeReader;
import com.recall.problemset.application.QuestionReader;
import com.recall.problemset.application.dto.QuestionInfo;
import com.recall.study.application.StudyAccessReader;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 교착 상태(SQLState 40001) 재시도를 DB 없이 결정적으로 확인합니다. 저장소가 첫 호출에서 교착 상태 예외를 던지게 해
 * 우연한 겹침에 기대지 않습니다.
 */
class AttemptServiceRetryTest {

    private static final long USER = 1L;
    private static final long QUESTION = 2L;

    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final ReviewStateRepository states = mock(ReviewStateRepository.class);
    private final QuestionReader questionReader = mock(QuestionReader.class);
    private AttemptService service;

    @BeforeEach
    void setUp() {
        when(questionReader.getQuestion(QUESTION)).thenReturn(Optional.of(
                new QuestionInfo(QUESTION, 3L, 4L, "문제집", 1, "문제", "정답", "기준")));
        OpenRangeReader openRange = mock(OpenRangeReader.class);
        when(openRange.isOpen(3L, QUESTION)).thenReturn(true);
        Clock clock = Clock.fixed(Instant.parse("2026-12-13T01:00:00Z"), ZoneId.of("Asia/Seoul"));
        service = new AttemptService(attempts, states, questionReader, mock(StudyAccessReader.class), openRange,
                clock, mock(PlatformTransactionManager.class));
    }

    private static CannotAcquireLockException deadlock() {
        return new CannotAcquireLockException("Deadlock found when trying to get lock",
                new SQLException("Deadlock found when trying to get lock; try restarting transaction", "40001", 1213));
    }

    private static CannotAcquireLockException lockWaitTimeout() {
        return new CannotAcquireLockException("Lock wait timeout exceeded",
                new SQLException("Lock wait timeout exceeded; try restarting transaction", "HY000", 1205));
    }

    private static SubmitAttemptRequest submitRequest() {
        return new SubmitAttemptRequest("답", Confidence.CONFIDENT);
    }

    private static Attempt savedAttempt(long id) {
        Attempt attempt = Attempt.submit(USER, QUESTION, "답", Confidence.CONFIDENT, "기준", true);
        ReflectionTestUtils.setField(attempt, "id", id);
        return attempt;
    }

    @Test
    void submitRetriesAfterDeadlockAndSucceeds() {
        when(attempts.save(any(Attempt.class))).thenThrow(deadlock()).thenReturn(savedAttempt(10L));

        assertThat(service.submit(USER, QUESTION, submitRequest()).attemptId()).isEqualTo(10L);

        verify(attempts, times(2)).save(any(Attempt.class));
    }

    @Test
    void submitAfterDeadlockFindsTheOtherAttemptAndRespondsInProgressWithItsId() {
        when(attempts.save(any(Attempt.class))).thenThrow(deadlock());
        // 첫 시도의 확인에서는 없고, 다시 시도한 확인에서는 다른 요청이 저장한 열린 풀이가 보인다
        when(attempts.findOpenAttempt(USER, QUESTION)).thenReturn(Optional.empty(), Optional.of(savedAttempt(77L)));

        assertThatThrownBy(() -> service.submit(USER, QUESTION, submitRequest()))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode().code()).isEqualTo("ATTEMPT_IN_PROGRESS");
                    assertThat(e.getDetails().get(0)).hasFieldOrPropertyWithValue("attemptId", 77L);
                });
        verify(attempts, times(1)).save(any(Attempt.class));
    }

    @Test
    void submitGivesUpAfterThreeDeadlocksAndThrowsTheException() {
        when(attempts.save(any(Attempt.class))).thenThrow(deadlock());

        assertThatThrownBy(() -> service.submit(USER, QUESTION, submitRequest()))
                .isInstanceOf(CannotAcquireLockException.class);

        verify(attempts, times(3)).save(any(Attempt.class));
    }

    @Test
    void submitDoesNotRetryLockWaitTimeout() {
        when(attempts.save(any(Attempt.class))).thenThrow(lockWaitTimeout());

        assertThatThrownBy(() -> service.submit(USER, QUESTION, submitRequest()))
                .isInstanceOf(CannotAcquireLockException.class);

        verify(attempts, times(1)).save(any(Attempt.class));
    }

    @Test
    void gradeRetriesAfterDeadlockAndSucceeds() {
        when(attempts.findById(5L)).thenAnswer(inv -> Optional.of(savedAttempt(5L))); // 시도마다 새 Entity
        when(states.findForGrading(USER, QUESTION)).thenReturn(Optional.empty());
        when(states.save(any(ReviewState.class))).thenThrow(deadlock()).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.grade(USER, 5L, new GradeRequest(GradeResult.O)).step()).isEqualTo(1);

        verify(states, times(2)).save(any(ReviewState.class));
    }

    @Test
    void gradeGivesUpAfterThreeDeadlocks() {
        when(attempts.findById(5L)).thenAnswer(inv -> Optional.of(savedAttempt(5L)));
        when(states.findForGrading(USER, QUESTION)).thenReturn(Optional.empty());
        when(states.save(any(ReviewState.class))).thenThrow(deadlock());

        assertThatThrownBy(() -> service.grade(USER, 5L, new GradeRequest(GradeResult.O)))
                .isInstanceOf(CannotAcquireLockException.class);

        verify(states, times(3)).save(any(ReviewState.class));
    }
}
