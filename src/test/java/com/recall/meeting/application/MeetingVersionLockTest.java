package com.recall.meeting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.meeting.domain.Meeting;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.persistence.PersistenceException;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * 잠금 대기 시간 초과와 교착 상태는 DB로 재현하기 어려워, {@code EntityManager}가 예외를 던지게 해 충돌 코드로 바뀌는지 확인합니다.
 */
class MeetingVersionLockTest {

    static Stream<PersistenceException> lockFailures() {
        return Stream.of(new OptimisticLockException(), new PessimisticLockException(), new LockTimeoutException());
    }

    @ParameterizedTest
    @MethodSource("lockFailures")
    void lockFailureBecomesConcurrentModification(PersistenceException failure) {
        EntityManager entityManager = mock(EntityManager.class);
        Meeting meeting = Meeting.create(1L, "모임", LocalDate.of(2026, 12, 14));
        doThrow(failure).when(entityManager).lock(meeting, LockModeType.PESSIMISTIC_FORCE_INCREMENT);

        assertThatThrownBy(() -> new MeetingVersionLock(entityManager).forceIncrement(meeting))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(GlobalErrorCode.CONCURRENT_MODIFICATION));
    }
}
