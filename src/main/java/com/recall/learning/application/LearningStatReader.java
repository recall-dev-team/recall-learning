package com.recall.learning.application;

import com.recall.learning.application.dto.FirstAttemptStatInfo;
import com.recall.learning.domain.AttemptRepository;
import com.recall.learning.domain.FirstAttemptCount;
import com.recall.learning.domain.MemberCompletedCount;
import com.recall.study.application.StudyAccessReader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * meeting에 제공하는 learning 계약: 첫 풀이 통계, 범위 진행 현황, 학습 시작 여부.
 *
 * <p>공통 규칙: 권한은 부르는 쪽이 먼저 확인하고, 이 계약은 다시 확인하지 않습니다. 새 트랜잭션을 열지 않고
 * 부르는 쪽 트랜잭션에 참여합니다. 통계는 활동 중인(ACTIVE) 구성원의 기록만 세며, {@link #hasAnyAttempt}만 예외입니다.
 */
@Component
public class LearningStatReader {

    private final AttemptRepository attemptRepository;
    private final StudyAccessReader studyAccessReader;

    public LearningStatReader(AttemptRepository attemptRepository, StudyAccessReader studyAccessReader) {
        this.attemptRepository = attemptRepository;
        this.studyAccessReader = studyAccessReader;
    }

    /**
     * 문제별 첫 풀이 집계({@code questionIds} 순서). 활동 중인 구성원의 첫 풀이 중 채점 완료만 셉니다.
     * 푼 사람이 없는 문제도 0으로 포함합니다. {@code confidentWrong}은 확신(CONFIDENT)하고 틀린(X) 수입니다.
     */
    public List<FirstAttemptStatInfo> firstAttemptStats(Long studyId, List<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return List.of();
        }
        List<Long> memberIds = studyAccessReader.activeMemberIds(studyId);
        Map<Long, FirstAttemptCount> byQuestion = new HashMap<>();
        if (!memberIds.isEmpty()) {
            for (FirstAttemptCount count : attemptRepository.aggregateGradedFirstAttempts(questionIds, memberIds)) {
                byQuestion.put(count.questionId(), count);
            }
        }
        return questionIds.stream().map(id -> toInfo(id, byQuestion.get(id))).toList();
    }

    private FirstAttemptStatInfo toInfo(Long questionId, FirstAttemptCount count) {
        if (count == null) {
            return new FirstAttemptStatInfo(questionId, 0, 0, 0, 0);
        }
        return new FirstAttemptStatInfo(questionId, (int) count.total(), (int) count.oCount(),
                (int) count.xCount(), (int) count.confidentWrong());
    }

    /** 구성원별 첫 풀이 채점 완료 수(userId → 완료 수). 활동 중인 구성원은 0이어도 모두 포함합니다. */
    public Map<Long, Integer> completedCountByMember(Long studyId, List<Long> questionIds) {
        List<Long> memberIds = studyAccessReader.activeMemberIds(studyId);
        Map<Long, Integer> result = new LinkedHashMap<>();
        memberIds.forEach(id -> result.put(id, 0));
        if (memberIds.isEmpty() || questionIds.isEmpty()) {
            return result;
        }
        for (MemberCompletedCount count : attemptRepository.countGradedFirstAttemptsByUser(questionIds, memberIds)) {
            result.put(count.userId(), (int) count.completed());
        }
        return result;
    }

    /**
     * 제출 기록이 하나라도 있는지. 모임 범위 변경·취소의 {@code LEARNING_STARTED} 판단에 씁니다.
     * 채점 전 풀이와 탈퇴한 사람의 풀이도 셉니다.
     */
    public boolean hasAnyAttempt(List<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return false;
        }
        return attemptRepository.existsByQuestionIdIn(questionIds);
    }
}
