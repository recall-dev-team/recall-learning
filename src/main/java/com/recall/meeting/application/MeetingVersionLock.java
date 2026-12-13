package com.recall.meeting.application;

import com.recall.global.error.BusinessException;
import com.recall.global.error.GlobalErrorCode;
import com.recall.meeting.domain.Meeting;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import org.springframework.stereotype.Component;

/**
 * 모임을 바꾸는 요청이 겹칠 때 늦은 쪽을 막으려고, 모임을 읽은 직후 모임 버전을 바로 올립니다. 범위 변경, 안건 확정, 토론 결과
 * 저장, 모임 완료가 씁니다. 범위·안건·결과는 모임 행의 값을 바꾸지 않아 {@code @Version}만으로는 충돌이 잡히지 않기 때문입니다.
 *
 * <p>버전을 커밋 직전에 올리면 두 요청이 범위·안건 줄의 잠금을 서로 다른 순서로 잡아 교착 상태(500)가 날 수 있어 처음에 올립니다.
 */
@Component
class MeetingVersionLock {

    private final EntityManager entityManager;

    MeetingVersionLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * 모임 버전을 바로 올립니다(UPDATE ... WHERE version = 읽은 값). 다른 요청이 먼저 올렸으면 그 요청이 끝날 때까지 기다린 뒤
     * 바뀐 행이 없어 충돌이 됩니다. 이 호출은 Repository를 거치지 않아 Spring의 예외 변환이 없으므로 여기서 코드로 바꿉니다.
     *
     * @throws BusinessException 다른 요청이 먼저 바꿨으면 400 {@code CONCURRENT_MODIFICATION}
     */
    void forceIncrement(Meeting meeting) {
        try {
            entityManager.lock(meeting, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        } catch (OptimisticLockException e) {
            throw new BusinessException(GlobalErrorCode.CONCURRENT_MODIFICATION);
        }
    }
}
